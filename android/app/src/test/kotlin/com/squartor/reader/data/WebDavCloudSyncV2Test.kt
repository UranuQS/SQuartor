package com.squartor.reader.data

import android.app.Application
import com.squartor.reader.comic.RemoteComicMeta
import com.squartor.reader.comic.VeneraCookie
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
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

    @Test
    fun bidirectionalSync_preservesNewerLocalBrightnessModeOverOlderRemoteSnapshot() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)

        val oldRemoteStyle = ReadingStyle(brightnessMode = AppBrightnessMode.light, fontSize = 18f)
        val newerLocalStyle = ReadingStyle(brightnessMode = AppBrightnessMode.system, fontSize = 20f)
        val t1Remote = 1_760_000_000_000L
        val t2Local = 1_760_000_600_000L
        val t3NewerRemote = 1_760_001_200_000L

        val oldPayload = repo.buildCloudSyncPayload(
            books = emptyList(),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = t1Remote,
            style = oldRemoteStyle,
            styleUpdatedAtMillis = t1Remote,
        )

        // Bidirectional sync with newer local style must keep local `system` mode instead of reverting to `light`.
        val keptLocal = repo.mergeCloudSyncPayload(
            payload = oldPayload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localStyle = newerLocalStyle,
            localStyleUpdatedAtMillis = t2Local,
            preferRemoteSettings = false,
        )
        assertFalse(keptLocal.styleChanged)
        assertEquals(AppBrightnessMode.system, keptLocal.style?.brightnessMode)
        assertFalse(keptLocal.shouldApplyOnlineBrowsePrefs)

        // Fresh install (localStyleUpdatedAtMillis == 0L) restores remote style cleanly.
        val freshRestore = repo.mergeCloudSyncPayload(
            payload = oldPayload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localStyle = newerLocalStyle,
            localStyleUpdatedAtMillis = 0L,
            preferRemoteSettings = false,
        )
        assertTrue(freshRestore.styleChanged)
        assertEquals(AppBrightnessMode.light, freshRestore.style?.brightnessMode)

        // Explicit forced download (`preferRemoteSettings = true`) overrides newer local style.
        val forcedPull = repo.mergeCloudSyncPayload(
            payload = oldPayload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localStyle = newerLocalStyle,
            localStyleUpdatedAtMillis = t2Local,
            preferRemoteSettings = true,
        )
        assertTrue(forcedPull.styleChanged)
        assertEquals(AppBrightnessMode.light, forcedPull.style?.brightnessMode)

        // Newer remote snapshot (t3 > t2) updates older local device during bidirectional sync.
        val newerRemotePayload = repo.buildCloudSyncPayload(
            books = emptyList(),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = t3NewerRemote,
            style = ReadingStyle(brightnessMode = AppBrightnessMode.dark, fontSize = 22f),
            styleUpdatedAtMillis = t3NewerRemote,
        )
        val pulledNewer = repo.mergeCloudSyncPayload(
            payload = newerRemotePayload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localStyle = newerLocalStyle,
            localStyleUpdatedAtMillis = t2Local,
            preferRemoteSettings = false,
        )
        assertTrue(pulledNewer.styleChanged)
        assertEquals(AppBrightnessMode.dark, pulledNewer.style?.brightnessMode)
        assertEquals(t3NewerRemote, pulledNewer.styleUpdatedAtMillis)
    }

    @Test
    fun reconcileOnlineChapterExpansion_unmarksFinishedOnlyWhenNewChaptersArrive() {
        val chapters45 = (1..45).map { idx ->
            ReaderChapter(title = "第 $idx 话", href = "ep-$idx", filePath = "sq-webcomic-ep://demo/1/ep-$idx")
        }
        val finishedComic = BookEntry(
            id = "webcomic_demo_1",
            title = "连载漫画",
            author = "作者",
            format = BookFormat.webComic,
            bookDir = "/books/webcomic_demo_1",
            sourcePath = "sq-webcomic-book://demo/1",
            importedAtMillis = 1_750_000_000_000L,
            chapters = chapters45,
            currentChapterIndex = 44,
            progress = 1.0,
            finishedAtMillis = 1_755_000_000_000L,
        )
        assertTrue(finishedComic.isFinished)

        // Two new chapters published (45 -> 47): unmark finished, rescale progress to 45/47, keep position at Ch. 45.
        val (expandedFinishedAt, expandedProgress) = finishedComic.reconcileOnlineChapterExpansion(
            newChapterCount = 47,
            nextChapterIndex = 44,
        )
        assertNull(expandedFinishedAt)
        assertEquals(45.0 / 47.0, expandedProgress, 0.0001)
        val updatedComic = finishedComic.copy(
            chapters = chapters45 + listOf(
                ReaderChapter("第 46 话", "ep-46", "sq-webcomic-ep://demo/1/ep-46"),
                ReaderChapter("第 47 话", "ep-47", "sq-webcomic-ep://demo/1/ep-47"),
            ),
            finishedAtMillis = expandedFinishedAt,
            progress = expandedProgress,
        )
        assertFalse(updatedComic.isFinished)
        assertEquals(44, updatedComic.currentChapterIndex)

        // Source glitch returning fewer chapters must NOT clear finished state.
        val (glitchedFinishedAt, glitchedProgress) = finishedComic.reconcileOnlineChapterExpansion(
            newChapterCount = 40,
            nextChapterIndex = 39,
        )
        assertEquals(1_755_000_000_000L, glitchedFinishedAt)
        assertEquals(1.0, glitchedProgress, 0.0001)

        // Local EPUB book stays finished regardless of chapter count checks.
        val localEpub = finishedComic.copy(id = "local_epub_1", format = BookFormat.epub)
        val (localFinishedAt, localProgress) = localEpub.reconcileOnlineChapterExpansion(
            newChapterCount = 50,
            nextChapterIndex = 44,
        )
        assertEquals(1_755_000_000_000L, localFinishedAt)
        assertEquals(1.0, localProgress, 0.0001)
    }

    @Test
    fun veneraBidirectionalCloudMerge_neverWipesLocalLoginStatusWithStaleCloudFalseFlag() {
        val tmpRoot = Files.createTempDirectory("squartor_venera_login_preserve").toFile()
        try {
            val dir = File(tmpRoot, "venera")
            val cacheDir = File(tmpRoot, "cache")
            val scriptsDir = File(dir, "scripts").apply { mkdirs() }
            File(scriptsDir, "demo.js").writeText("class Demo extends ComicSource { key = 'demo'; }", Charsets.UTF_8)
            val rec = VeneraSourceRecord(
                key = "demo",
                name = "Demo",
                version = "1.0.0",
                scriptFileName = "demo.js",
                enabled = true,
                isLoggedIn = true,
                loggedInUsername = "WebView",
            )
            File(dir, "sources_manifest.json").writeText(JSONArray().put(rec.toJson()).toString(), Charsets.UTF_8)

            // Simulate a source logged in via manual WebView fallback (manifest had isLoggedIn=true,
            // while disk data JSON did not yet contain __sq_logged_in).
            val repo = VeneraSourceRepository(dir, cacheDir)
            assertTrue("Reload must self-heal manifest login status", repo.sources.value.single().isLoggedIn)
            assertTrue("Storage flag must be self-healed to true", repo.storage.isLogged("demo"))

            // Simulate an older cloud snapshot uploaded before login containing __sq_logged_in=false
            val staleCloudSnapshot = JSONObject().apply {
                put(
                    "sources",
                    JSONArray().put(
                        JSONObject().apply {
                            put("record", rec.copy(isLoggedIn = false, loggedInUsername = "").toJson())
                            put("scriptContent", "class Demo extends ComicSource { key = 'demo'; }")
                        },
                    ),
                )
                put(
                    "sourceData",
                    JSONObject().put(
                        "demo",
                        JSONObject().apply {
                            put("__sq_logged_in", false)
                            put("__sq_logged_user", "")
                        },
                    ),
                )
            }

            kotlinx.coroutines.runBlocking {
                repo.importCloudSyncSnapshot(staleCloudSnapshot, overwriteExisting = false)
            }
            assertTrue("Bidirectional merge must NOT wipe local login status", repo.sources.value.single().isLoggedIn)
            assertEquals("WebView", repo.sources.value.single().loggedInUsername)
            assertTrue(repo.storage.isLogged("demo"))
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun cloudSyncSettings_autoDownloadOnStartupDefaultsTrueAndRoundTrips() {
        val legacyJson = JSONObject().apply {
            put("enabled", true)
            put("endpoint", "https://dav.example.org/sync/")
            put("username", "demo")
            put("password", "secret")
        }
        val legacyParsed = com.squartor.reader.model.CloudSyncSettings.fromJson(legacyJson)
        assertTrue(legacyParsed.autoDownloadOnStartup)

        val disabled = legacyParsed.copy(autoDownloadOnStartup = false)
        val roundTripped = com.squartor.reader.model.CloudSyncSettings.fromJson(disabled.toJson())
        assertFalse(roundTripped.autoDownloadOnStartup)
    }

    @Test
    fun editedLocalBookMetadataAndCustomCover_roundTripOnMergeAndPendingBackfill() {
        val tmpRoot = Files.createTempDirectory("squartor-meta-sync").toFile()
        try {
            val oldDir = File(tmpRoot, "books/old_id").apply { mkdirs() }
            val customCover = File(oldDir, "custom_cover_12345.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x01, 0x02, 0x03, 0x04))
            }
            val editedLocalBook = BookEntry(
                id = "old_id",
                title = "用户精修书名",
                author = "用户精修作者",
                format = BookFormat.epub,
                bookDir = oldDir.absolutePath,
                sourcePath = "/storage/emulated/0/Download/raw_book.epub",
                importedAtMillis = 1_710_000_000_000L,
                chapters = emptyList(),
                coverPath = customCover.absolutePath,
                fileSizeBytes = 20480L,
                sourceSha256 = "feedface1234567890abcdef",
                synopsis = "自定义简介内容",
                tags = listOf("精校", "收藏"),
                metaUpdatedAtMillis = 1_710_005_000_000L,
            )

            val payload = BookRepositoryPersistence.buildCloudSyncPayload(
                books = listOf(editedLocalBook),
                shelves = listOf("默认书架"),
                readingStats = emptyMap(),
            )

            // Case 1: Fresh install re-imports raw epub with unedited metadata, then runs WebDAV download
            val newDir = File(tmpRoot, "books/new_id").apply { mkdirs() }
            val reimportedRawBook = BookEntry(
                id = "new_id",
                title = "raw_book",
                author = "未知作者",
                format = BookFormat.epub,
                bookDir = newDir.absolutePath,
                sourcePath = "/storage/emulated/0/Download/raw_book.epub",
                importedAtMillis = 1_720_000_000_000L,
                chapters = emptyList(),
                coverPath = null,
                fileSizeBytes = 20480L,
                sourceSha256 = "feedface1234567890abcdef",
            )

            val merged = BookRepositoryPersistence.mergeCloudSyncPayload(
                payload = payload,
                localBooks = listOf(reimportedRawBook),
                localShelves = listOf("默认书架"),
                localReadingStats = emptyMap(),
                booksRootDirForOnline = File(tmpRoot, "books"),
                preferRemoteSettings = false,
            )
            assertTrue(merged.booksChanged)
            val restored = merged.books.single()
            assertEquals("用户精修书名", restored.title)
            assertEquals("用户精修作者", restored.author)
            assertEquals("自定义简介内容", restored.synopsis)
            assertEquals(listOf("精校", "收藏"), restored.tags)
            val restoredCoverPath = restored.coverPath
            assertNotNull(restoredCoverPath)
            assertTrue(File(restoredCoverPath!!).isFile)
            assertTrue(File(restoredCoverPath).name.startsWith("custom_cover"))

            // Case 2: Legacy cloud payload WITHOUT metaUpdatedAt still restores edited title/author on manual download
            val legacyBooks = payload.getJSONArray("books")
            legacyBooks.getJSONObject(0).remove("metaUpdatedAt")
            val legacyMerged = BookRepositoryPersistence.mergeCloudSyncPayload(
                payload = payload,
                localBooks = listOf(reimportedRawBook),
                localShelves = listOf("默认书架"),
                localReadingStats = emptyMap(),
                booksRootDirForOnline = File(tmpRoot, "books"),
                preferRemoteSettings = true,
            )
            assertEquals("用户精修书名", legacyMerged.books.single().title)
            assertEquals("用户精修作者", legacyMerged.books.single().author)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun legadoWebStorageSnapshot_roundTripsAndRejectsUnrefreshableExpiredBearerJwt() {
        val tmpRoot = Files.createTempDirectory("squartor-legado-webstorage").toFile()
        try {
            val expiredPayload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"sub":"u1","exp":1700000000}""".toByteArray(Charsets.UTF_8))
            val expiredJwt = "eyJhbGciOiJIUzI1NiJ9.$expiredPayload.sig123"
            val sourceUrl = "https://spa-novel.example.com"

            val srcRepo = com.squartor.reader.novel.LegadoSourceRepository(
                sourcesRootDir = File(tmpRoot, "src_a"),
                cacheRootDir = File(tmpRoot, "cache_a"),
                customHttpExecutor = { _, _, _, _ ->
                    com.squartor.reader.comic.VeneraHttpResponse(200, emptyMap(), ByteArray(0), sourceUrl)
                },
            )
            // Only expired Bearer JWT, NO webLocalStorage -> must NOT report logged in
            srcRepo.importSourceCookies(
                sourceUrl = sourceUrl,
                targetUrl = sourceUrl,
                rawCookieHeader = "",
                extraHeaders = mapOf("Authorization" to "Bearer $expiredJwt"),
            )
            assertFalse(srcRepo.hasSavedLoginState(sourceUrl))

            // Once webLocalStorage refresh token is captured -> reports logged in & round-trips through cloud sync
            srcRepo.importSourceCookies(
                sourceUrl = sourceUrl,
                targetUrl = sourceUrl,
                rawCookieHeader = "",
                extraHeaders = mapOf("Authorization" to "Bearer $expiredJwt"),
                webLocalStorage = mapOf("auth_refresh_token" to "rt_demo_999", "user_profile" to """{"id":1}"""),
            )
            assertTrue(srcRepo.hasSavedLoginState(sourceUrl))

            val snapshot = srcRepo.exportCloudSyncSnapshot()
            val dstRepo = com.squartor.reader.novel.LegadoSourceRepository(
                sourcesRootDir = File(tmpRoot, "src_b"),
                cacheRootDir = File(tmpRoot, "cache_b"),
                customHttpExecutor = { _, _, _, _ ->
                    com.squartor.reader.comic.VeneraHttpResponse(200, emptyMap(), ByteArray(0), sourceUrl)
                },
            )
            val changed = dstRepo.importCloudSyncSnapshot(snapshot, overwriteExisting = true)
            assertTrue(changed > 0)
            assertTrue(dstRepo.hasSavedLoginState(sourceUrl))
            assertEquals("rt_demo_999", dstRepo.findSavedWebLocalStorage(sourceUrl)["auth_refresh_token"])
        } finally {
            tmpRoot.deleteRecursively()
        }
    }

    @Test
    fun localSeriesRenameAndReorder_preservedAcrossDiskReloadAndStaleCloudStartupMerge() {
        val repo = BookRepository(RuntimeEnvironment.getApplication())
        val baseTime = 1_760_000_000_000L
        val oldRemoteBook = BookEntry(
            id = "vol-1",
            title = "败北女主太多了！ 1",
            author = "雨森焚火",
            format = BookFormat.epub,
            bookDir = "/books/vol1",
            sourcePath = "/storage/emulated/0/Download/vol1.epub",
            importedAtMillis = baseTime,
            chapters = listOf(ReaderChapter("第一章", "c1", "c1")),
            seriesOverride = "败犬女主太多了！",
            seriesOrder = 2,
            shelfName = "轻小说",
            sourceSha256 = "11112222333344445555666677778888",
            metaUpdatedAtMillis = baseTime + 1_000L,
        )
        val staleCloudPayload = repo.buildCloudSyncPayload(
            books = listOf(oldRemoteBook),
            shelves = listOf("轻小说"),
            readingStats = emptyMap(),
        )

        // User renames series & reorders locally (stamps newer metaUpdatedAtMillis) and commits to disk
        val locallyRenamedBook = oldRemoteBook.copy(
            seriesOverride = "败犬女主太多了！test",
            seriesOrder = 0,
            shelfName = "在追",
            metaUpdatedAtMillis = baseTime + 60_000L,
        )
        assertTrue(repo.saveBooksSync(listOf(locallyRenamedBook)))
        val reloadedFromDisk = repo.loadBooksFast()
        assertEquals(1, reloadedFromDisk.size)
        assertEquals("败犬女主太多了！test", reloadedFromDisk.single().seriesOverride)
        assertEquals(0, reloadedFromDisk.single().seriesOrder)
        assertEquals(baseTime + 60_000L, reloadedFromDisk.single().metaUpdatedAtMillis)

        // Cold-start auto-download merges stale cloud snapshot (`preferRemoteSettings = false`):
        // MUST NOT clobber newer local series rename, reorder, or shelf move!
        val mergedAfterKill = repo.mergeCloudSyncPayload(
            payload = staleCloudPayload,
            localBooks = reloadedFromDisk,
            localShelves = listOf("轻小说", "在追"),
            localReadingStats = emptyMap(),
            preferRemoteSettings = false,
        )
        val survived = mergedAfterKill.books.single()
        assertEquals("败犬女主太多了！test", survived.seriesOverride)
        assertEquals(0, survived.seriesOrder)
        assertEquals("在追", survived.shelfName)

        // Legacy stale cloud snapshot WITHOUT metaUpdatedAt must also NOT clobber locally renamed book
        val legacyPayload = JSONObject(staleCloudPayload.toString())
        legacyPayload.getJSONArray("books").getJSONObject(0).remove("metaUpdatedAt")
        val mergedLegacy = repo.mergeCloudSyncPayload(
            payload = legacyPayload,
            localBooks = reloadedFromDisk,
            localShelves = listOf("轻小说", "在追"),
            localReadingStats = emptyMap(),
            preferRemoteSettings = false,
        )
        assertEquals("败犬女主太多了！test", mergedLegacy.books.single().seriesOverride)
        assertEquals(0, mergedLegacy.books.single().seriesOrder)

        // Newer remote rename from another device DOES update local cleanly
        val newerRemoteBook = locallyRenamedBook.copy(
            seriesOverride = "败犬女主新合集",
            seriesOrder = 1,
            metaUpdatedAtMillis = baseTime + 120_000L,
        )
        val newerCloudPayload = repo.buildCloudSyncPayload(
            books = listOf(newerRemoteBook),
            shelves = listOf("轻小说", "在追"),
            readingStats = emptyMap(),
        )
        val mergedNewer = repo.mergeCloudSyncPayload(
            payload = newerCloudPayload,
            localBooks = reloadedFromDisk,
            localShelves = listOf("轻小说", "在追"),
            localReadingStats = emptyMap(),
            preferRemoteSettings = false,
        )
        assertEquals("败犬女主新合集", mergedNewer.books.single().seriesOverride)
        assertEquals(1, mergedNewer.books.single().seriesOrder)
    }

    @Test
    fun deletedOnlineComic_tombstoneBlocksColdStartResurrectionAndAllowsLaterReAdd() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val baseTime = System.currentTimeMillis() - 300_000L

        val onlineComic = BookEntry(
            id = "comic-uuid-8888",
            title = "妖怪与我",
            author = "ふに・与9",
            format = BookFormat.webComic,
            bookDir = "",
            sourcePath = "webcomic://demo_comic/12345",
            importedAtMillis = baseTime,
            lastReadAtMillis = baseTime + 10_000L,
            chapters = listOf(ReaderChapter("卷01", "ep1", "ep1")),
            remoteComicMeta = RemoteComicMeta(
                sourceKey = "demo_comic",
                sourceName = "DemoComic",
                comicId = "12345",
                coverUrl = "https://example.invalid/cover.jpg",
            ),
        )
        val staleCloudPayload = repo.buildCloudSyncPayload(
            books = listOf(onlineComic),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = baseTime + 20_000L,
        )

        // 1. User deletes the online comic locally -> tombstone persisted on disk
        val deletedAt = baseTime + 60_000L
        val recordedTombstones = repo.recordDeletedBookTombstones(listOf(onlineComic), deletedAt)
        assertTrue(recordedTombstones.containsKey("comic:demo_comic|12345"))
        val reloadedTombstones = repo.loadDeletedBookTombstones()
        assertEquals(deletedAt, reloadedTombstones["comic:demo_comic|12345"])

        // 2. Cold-start WebDAV auto-download pulls stale cloud snapshot containing the deleted comic:
        //    MUST NOT resurrect the deleted online comic onto Shelf!
        val afterColdStart = repo.mergeCloudSyncPayload(
            payload = staleCloudPayload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            preferRemoteSettings = false,
            localDeletedBookTombstones = reloadedTombstones,
        )
        assertTrue("Deleted online comic must not resurrect on cold-start WebDAV merge", afterColdStart.books.isEmpty())
        assertFalse(afterColdStart.booksChanged)

        // 3. Uploading with tombstones propagates deletion cleanly to a second device with older activity
        val syncedPayloadWithTombstone = repo.buildCloudSyncPayload(
            books = emptyList(),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = deletedAt + 5_000L,
            deletedBookTombstones = reloadedTombstones,
        )
        assertTrue(syncedPayloadWithTombstone.has("deletedBooks"))
        val deviceBMerge = repo.mergeCloudSyncPayload(
            payload = syncedPayloadWithTombstone,
            localBooks = listOf(onlineComic),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            preferRemoteSettings = false,
            localDeletedBookTombstones = emptyMap(),
        )
        assertTrue("Remote newer tombstone must remove stale online comic on Device B", deviceBMerge.books.isEmpty())
        assertTrue(deviceBMerge.booksChanged)

        // 4. User later intentionally re-adds the same online comic (newer timestamp + cleared tombstone):
        //    book MUST survive cloud merge and clear stale tombstone!
        val reAddedComic = onlineComic.copy(
            id = "comic-uuid-9999",
            importedAtMillis = deletedAt + 60_000L,
            lastReadAtMillis = null,
        )
        repo.clearDeletedBookTombstones(listOf(reAddedComic))
        assertTrue(repo.loadDeletedBookTombstones().isEmpty())
        val afterReAddMerge = repo.mergeCloudSyncPayload(
            payload = syncedPayloadWithTombstone,
            localBooks = listOf(reAddedComic),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            preferRemoteSettings = false,
            localDeletedBookTombstones = emptyMap(),
        )
        assertEquals(1, afterReAddMerge.books.size)
        assertEquals("comic-uuid-9999", afterReAddMerge.books.single().id)
        assertFalse(afterReAddMerge.deletedBookTombstones.containsKey("comic:demo_comic|12345"))
    }

    @Test
    fun perFieldStyleMerge_keepsIndependentChangesOnBothDevicesAndIgnoresUntouchedDefaults() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)

        // Device A configured custom reading layout + glass blur + online comic extension at T=1000..2000
        val remoteStyle = ReadingStyle(
            fontSize = 24f,
            glassBlurLevel = 0.25f,
            onlineComicExtensionEnabled = true,
            seriesDrawerGridMode = false,
            statsGroupBySeries = true,
        )
        val remotePayload = repo.buildCloudSyncPayload(
            books = emptyList(),
            shelves = emptyList(),
            readingStats = emptyMap(),
            style = remoteStyle,
            styleUpdatedAtMillis = 2_000L,
            styleFieldTimestamps = mapOf(
                "fontSize" to 1_500L,
                "glassBlurLevel" to 1_800L,
                "onlineComicExtensionEnabled" to 2_000L,
                "seriesDrawerGridMode" to 1_700L,
                "statsGroupBySeries" to 1_700L,
            ),
        )

        // Device B is freshly installed and ONLY toggled brightnessMode at T=5000 (later than remote!)
        val localStyle = ReadingStyle(brightnessMode = com.squartor.reader.model.AppBrightnessMode.dark)
        repo.saveStyle(localStyle, updatedAtMillis = 5_000L, touchTimestamp = true)
        val localFieldTs = repo.loadStyleFieldTimestamps()
        assertEquals(5_000L, localFieldTs["brightnessMode"])
        assertNull("Untouched default fontSize must not be stamped", localFieldTs["fontSize"])

        val merged = repo.mergeCloudSyncPayload(
            payload = remotePayload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localStyle = localStyle,
            localStyleUpdatedAtMillis = 5_000L,
            localStyleFieldTimestamps = localFieldTs,
            preferRemoteSettings = false,
        )

        assertTrue(merged.styleChanged)
        val resultStyle = requireNotNull(merged.style)
        // Local newer toggle MUST survive
        assertEquals(com.squartor.reader.model.AppBrightnessMode.dark, resultStyle.brightnessMode)
        // Remote settings on untouched fields MUST sync over
        assertEquals(24f, resultStyle.fontSize, 0.01f)
        assertEquals(0.25f, resultStyle.glassBlurLevel, 0.01f)
        assertTrue(resultStyle.onlineComicExtensionEnabled)
        assertFalse(resultStyle.seriesDrawerGridMode)
        assertTrue(resultStyle.statsGroupBySeries)
        assertEquals(5_000L, merged.styleFieldTimestamps["brightnessMode"])
        assertEquals(1_500L, merged.styleFieldTimestamps["fontSize"])
    }

    @Test
    fun renderPerfLabCloudSync_mergesPerFieldLastWriteWins() {
        val app: Application = RuntimeEnvironment.getApplication()
        com.squartor.reader.ui.glass.RenderPerfLabState.resetToDefaults(app)
        com.squartor.reader.ui.glass.RenderPerfLabState.updateWaterfallMode(
            app,
            com.squartor.reader.ui.glass.LabWaterfallMode.Static,
        )
        val remote = JSONObject().apply {
            put("show_fps_hud", true) // device-local diagnostic UI: must be ignored on cloud import!
            put("waterfall_mode", com.squartor.reader.ui.glass.LabWaterfallMode.Off.name)
            put("waterfall_low_fps_24", true)
            put("throttle_preblur_during_scroll", true)
            put(
                "fieldTimestamps",
                JSONObject().apply {
                    put("show_fps_hud", System.currentTimeMillis() + 50_000L)
                    put("waterfall_mode", 1_000L) // older than local
                    put("waterfall_low_fps_24", System.currentTimeMillis() + 50_000L)
                    put("throttle_preblur_during_scroll", System.currentTimeMillis() + 50_000L)
                },
            )
        }
        val changed = com.squartor.reader.ui.glass.RenderPerfLabState.importCloudSyncJson(
            app,
            remote,
            overwriteAll = false,
        )
        assertTrue(changed)
        assertFalse("Device-local FPS HUD must NOT be turned on via cloud sync", com.squartor.reader.ui.glass.RenderPerfLabState.showFpsHud)
        assertTrue(com.squartor.reader.ui.glass.RenderPerfLabState.waterfallLowFps24)
        assertTrue(com.squartor.reader.ui.glass.RenderPerfLabState.throttlePreBlurDuringScroll)
        // Older remote waterfall_mode must not overwrite newer local value
        assertEquals(
            com.squartor.reader.ui.glass.LabWaterfallMode.Static,
            com.squartor.reader.ui.glass.RenderPerfLabState.waterfallMode,
        )
        val exported = com.squartor.reader.ui.glass.RenderPerfLabState.exportCloudSyncJson(app)
        assertFalse("Exported cloud sync JSON must exclude device-local show_fps_hud", exported.has("show_fps_hud"))
        com.squartor.reader.ui.glass.RenderPerfLabState.resetToDefaults(app)
    }

    @Test
    fun rereadReset_survivesLegacyCloudSyncAndPropagatesAcrossDevicesAndAllowsRefinish() {
        val repo = BookRepository(RuntimeEnvironment.getApplication())
        val baseBook = BookEntry(
            id = "b_reread_1",
            title = "示例重读书籍 1",
            author = "示例作者",
            format = BookFormat.epub,
            bookDir = "/tmp/reread1",
            sourcePath = "/tmp/reread1.epub",
            importedAtMillis = 500L,
            chapters = listOf(
                ReaderChapter(title = "第1章", href = "c1.xhtml", filePath = "/tmp/c1"),
                ReaderChapter(title = "第2章", href = "c2.xhtml", filePath = "/tmp/c2"),
            ),
            currentChapterIndex = 1,
            currentPage = 9,
            pageCount = 10,
            progress = 1.0,
            lastReadAtMillis = 1_000L,
            startedAtMillis = 800L,
            finishedAtMillis = 1_000L,
            sourceSha256 = "sha_reread_001",
            metaUpdatedAtMillis = 1_000L,
        )

        // 1. Legacy cloud snapshot (before `readingResetAt` existed) has finishedAt=1000, progress=1.0
        val legacyRemotePayload = repo.buildCloudSyncPayload(
            books = listOf(baseBook),
            shelves = emptyList(),
            readingStats = emptyMap(),
        )
        assertFalse(
            "Pre-reset book should not emit readingResetAt",
            legacyRemotePayload.getJSONArray("books").getJSONObject(0).has("readingResetAt"),
        )

        // Local user taps "重读" at T=2000, then opens Reader and reads to 5% at T=2500
        val localAfterReread = baseBook.copy(
            currentChapterIndex = 0,
            currentPage = 1,
            pageCount = 20,
            progress = 0.05,
            lastReadAtMillis = 2_500L,
            finishedAtMillis = null,
            readingResetAtMillis = 2_000L,
            metaUpdatedAtMillis = 2_000L,
        )
        assertEquals(2_000L, BookEntry.fromJson(localAfterReread.toJson()).readingResetAtMillis)

        val mergedSingle = repo.mergeCloudSyncPayload(
            payload = legacyRemotePayload,
            localBooks = listOf(localAfterReread),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        val mergedSingleBook = mergedSingle.books.single()
        assertNull("Legacy cloud finishedAt must NOT resurrect after reread", mergedSingleBook.finishedAtMillis)
        assertFalse("Book must NOT jump back to 100% finished after reread + cloud sync", mergedSingleBook.isFinished)
        assertEquals(0.05, mergedSingleBook.progress, 0.0001)
        assertEquals(2_000L, mergedSingleBook.readingResetAtMillis)

        // 2. Batch reread sets lastReadAtMillis = null locally; legacy cloud snapshot must NOT roll it back
        val localAfterBatchReread = baseBook.copy(
            currentChapterIndex = 0,
            currentPage = 0,
            pageCount = 1,
            progress = 0.0,
            lastReadAtMillis = null,
            finishedAtMillis = null,
            readingResetAtMillis = 2_000L,
            metaUpdatedAtMillis = 2_000L,
        )
        val mergedBatch = repo.mergeCloudSyncPayload(
            payload = legacyRemotePayload,
            localBooks = listOf(localAfterBatchReread),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        val mergedBatchBook = mergedBatch.books.single()
        assertNull("Batch reread finishedAt must stay null", mergedBatchBook.finishedAtMillis)
        assertNull("Batch reread null lastReadAtMillis must not be overwritten by older remote", mergedBatchBook.lastReadAtMillis)
        assertEquals(0.0, mergedBatchBook.progress, 0.0001)
        assertEquals(2_000L, mergedBatchBook.readingResetAtMillis)

        // 3. Cross-device propagation: Device A uploads reread snapshot; Device B (still at finished 100%) pulls it
        val rereadRemotePayload = repo.buildCloudSyncPayload(
            books = listOf(localAfterBatchReread),
            shelves = emptyList(),
            readingStats = emptyMap(),
        )
        val deviceBMerged = repo.mergeCloudSyncPayload(
            payload = rereadRemotePayload,
            localBooks = listOf(baseBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        assertTrue(deviceBMerged.booksChanged)
        val deviceBBook = deviceBMerged.books.single()
        assertNull("Device B must clear stale finishedAt on remote reread", deviceBBook.finishedAtMillis)
        assertNull("Device B must clear stale lastReadAt on remote batch reread", deviceBBook.lastReadAtMillis)
        assertEquals(0.0, deviceBBook.progress, 0.0001)
        assertEquals(0, deviceBBook.currentChapterIndex)
        assertEquals(2_000L, deviceBBook.readingResetAtMillis)

        // 4. Re-finishing later (T=3000 > T=2000) cleanly restores finished state and survives sync
        val localRefinished = localAfterReread.copy(
            currentChapterIndex = 1,
            currentPage = 9,
            pageCount = 10,
            progress = 1.0,
            lastReadAtMillis = 3_000L,
            finishedAtMillis = 3_000L,
            metaUpdatedAtMillis = 3_000L,
        )
        val singleRereadRemote = repo.buildCloudSyncPayload(
            books = listOf(localAfterReread),
            shelves = emptyList(),
            readingStats = emptyMap(),
        )
        val mergedRefinished = repo.mergeCloudSyncPayload(
            payload = singleRereadRemote,
            localBooks = listOf(localRefinished),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        val refinishedBook = mergedRefinished.books.single()
        assertEquals(3_000L, refinishedBook.finishedAtMillis)
        assertTrue(refinishedBook.isFinished)
        assertEquals(1.0, refinishedBook.progress, 0.0001)
    }
}
