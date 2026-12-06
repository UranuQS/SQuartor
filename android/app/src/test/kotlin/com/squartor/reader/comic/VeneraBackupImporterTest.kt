package com.squartor.reader.comic

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VeneraBackupImporterTest {

    @Test
    fun dartStringHash_matchesKnownVeneraComicTypeValues() {
        val expected = mapOf(
            "picacg" to 553570794,
            "ehentai" to 385625716,
            "jm" to 769844263,
            "hitomi" to 258019538,
            "wnacg" to 823512256,
            "nhentai" to 264196719,
            "copy_manga" to 557997769,
            "manga_dex" to 577718694,
        )
        expected.forEach { (key, hash) ->
            assertEquals(key, hash, VeneraDartStringHash.hash(key))
        }
    }

    @Test
    fun extractVeneraSourceKey_supportsVeneraClassFieldForms() {
        assertEquals(
            "demo_source",
            extractVeneraSourceKey(
                """
                class DemoSource extends ComicSource {
                    static key = "demo_source"
                }
                """.trimIndent(),
            ),
        )
        assertEquals(
            "object_source",
            extractVeneraSourceKey(
                """
                class ObjectSource extends ComicSource {
                    key: 'object_source'
                }
                """.trimIndent(),
            ),
        )
        assertNull(extractVeneraSourceKey("""const key = "not_a_source_field""""))
    }

    @Test
    fun cookieStore_honorsPathExpirySecureAndHostOnlyRules() {
        val store = VeneraCookieStore(null)
        val now = System.currentTimeMillis()
        store.setCookies(
            "https://example.com/login",
            listOf(
                VeneraCookie(
                    name = "host",
                    value = "host-value",
                    domain = "example.com",
                    path = "/",
                    hostOnly = true,
                ),
                VeneraCookie(
                    name = "domain",
                    value = "domain-value",
                    domain = ".example.com",
                    path = "/account",
                    secure = true,
                    hostOnly = false,
                ),
                VeneraCookie(
                    name = "expired",
                    value = "stale",
                    domain = "example.com",
                    expiresAtMillis = now - 1_000L,
                    hostOnly = true,
                ),
            ),
        )

        assertEquals("host=host-value", store.buildCookieHeader("https://example.com/"))
        assertEquals(
            setOf("host=host-value", "domain=domain-value"),
            store.buildCookieHeader("https://example.com/account/profile")
                .orEmpty()
                .split("; ")
                .toSet(),
        )
        assertEquals("domain=domain-value", store.buildCookieHeader("https://sub.example.com/account"))
        assertNull(store.buildCookieHeader("https://sub.example.com/"))
        assertEquals("host=host-value", store.buildCookieHeader("https://example.com/accounts"))
        assertEquals("host=host-value", store.buildCookieHeader("http://example.com/account/profile"))
        assertTrue(store.getCookies("https://example.com/").none { it.name == "expired" })

        store.ingestSetCookieHeaders(
            "https://example.com/login",
            mapOf(
                "Set-Cookie" to listOf(
                    "explicit_domain=shared; Domain=example.com; Path=/; Secure",
                    "request_host=private; Path=/",
                ),
            ),
        )
        assertEquals(
            "explicit_domain=shared",
            store.buildCookieHeader("https://sub.example.com/"),
        )
        assertNull(store.buildCookieHeader("https://sub.example.com/").orEmpty().takeIf {
            it.contains("request_host")
        })
    }

    @Test
    fun cookieStore_importPreservesExistingValuesByNameDomainAndPath() {
        val store = VeneraCookieStore(null)
        val now = System.currentTimeMillis()
        store.setCookies(
            "https://example.com/",
            listOf(
                VeneraCookie(
                    name = "token",
                    value = "existing",
                    domain = "example.com",
                    path = "/",
                    hostOnly = true,
                ),
            ),
        )

        val result = store.importCookies(
            listOf(
                VeneraCookie(
                    name = "token",
                    value = "expired-incoming",
                    domain = "example.com",
                    path = "/",
                    expiresAtMillis = now - 1_000L,
                    hostOnly = true,
                ),
                VeneraCookie(
                    name = "token",
                    value = "active-incoming",
                    domain = "example.com",
                    path = "/",
                    hostOnly = true,
                ),
                VeneraCookie(
                    name = "reader",
                    value = "new",
                    domain = "example.com",
                    path = "/reader",
                    hostOnly = true,
                ),
            ),
            overwriteExisting = false,
        )

        assertEquals(1, result.imported)
        assertEquals(1, result.skipped)
        assertEquals(1, result.expired)
        assertEquals("token=existing", store.buildCookieHeader("https://example.com/"))
        assertEquals(
            setOf("token=existing", "reader=new"),
            store.buildCookieHeader("https://example.com/reader/page")
                .orEmpty()
                .split("; ")
                .toSet(),
        )
    }

    @Test
    fun sourceStorage_mergeOnlyAddsMissingKeysByDefault() {
        val root = Files.createTempDirectory("venera_storage_merge").toFile()
        try {
            val storage = VeneraSourceStorage(root)
            assertEquals(
                2,
                storage.mergeData(
                    "demo_source",
                    mapOf("token" to "old", "quality" to "hd"),
                ),
            )
            assertEquals(
                1,
                storage.mergeData(
                    "demo_source",
                    mapOf("token" to "new", "mirror" to true),
                ),
            )
            assertEquals("old", storage.loadData("demo_source", "token"))
            assertEquals(true, storage.loadData("demo_source", "mirror"))

            assertEquals(
                2,
                storage.mergeSettings(
                    "demo_source",
                    mapOf("quality" to "hd", "thread" to 4),
                ),
            )
            assertEquals(
                0,
                storage.mergeSettings(
                    "demo_source",
                    mapOf("quality" to "sd"),
                ),
            )
            assertEquals("hd", storage.loadSetting("demo_source", "quality"))
            assertEquals(4, (storage.loadSetting("demo_source", "thread") as Number).toInt())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun inspect_readsRealSqliteAndZipLayoutWhileIgnoringUnsafePaths() = runBlocking {
        val root = Files.createTempDirectory("venera_import_inspect").toFile()
        val sourcesRoot = File(root, "sources").apply { mkdirs() }
        val imageRoot = File(root, "images").apply { mkdirs() }
        val repo = VeneraSourceRepository(sourcesRoot, imageRoot)
        try {
            val favoriteDb = File(root, "local_favorite.db")
            createFavoriteDb(favoriteDb)
            val cookieDb = File(root, "cookie.db")
            createCookieDb(cookieDb)
            val historyDb = File(root, "history.db")
            createHistoryDb(historyDb)
            val archive = File(root, "backup.venera")
            createArchive(
                archive = archive,
                favoriteDb = favoriteDb,
                cookieDb = cookieDb,
                historyDb = historyDb,
            )

            val importer = VeneraBackupImporter(RuntimeEnvironment.getApplication(), repo)
            importer.inspect(Uri.fromFile(archive)).use { session ->
                assertEquals(1, session.preview.sourceCount)
                assertEquals(1, session.preview.sourceDataCount)
                assertEquals(2, session.preview.folderCount)
                assertEquals(3, session.preview.comicCount)
                assertEquals(1, session.preview.localComicCount)
                assertEquals(1, session.preview.unresolvedComicCount)
                assertEquals(2, session.preview.cookieCount)
                assertEquals(2, session.preview.historyCount)
                assertTrue(session.preview.hasAppData)

                assertEquals(listOf("已完结", "稍后阅读"), session.folderNames)
                assertEquals("demo_source", session.sources.single().sourceKey)
                assertEquals("demo_source", session.sourceData.single().sourceKey)
                assertFalse(session.sources.any { it.originalName.contains("evil") })

                val importedComic = session.favoriteComics.first { it.id == "comic-1" }
                assertEquals(
                    linkedSetOf("已完结", "稍后阅读"),
                    importedComic.folders,
                )
                assertEquals("作者甲", importedComic.author)
                assertEquals(listOf("奇幻", "冒险"), importedComic.tags)
            }
        } finally {
            repo.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun inspect_rejectsOversizedSourceEntryBeforeExtraction() = runBlocking {
        val root = Files.createTempDirectory("venera_import_limit").toFile()
        val sourcesRoot = File(root, "sources").apply { mkdirs() }
        val imageRoot = File(root, "images").apply { mkdirs() }
        val repo = VeneraSourceRepository(sourcesRoot, imageRoot)
        try {
            val archive = File(root, "oversized.venera")
            ZipOutputStream(FileOutputStream(archive)).use { zos ->
                zos.putNextEntry(ZipEntry("comic_source/huge.js"))
                val chunk = ByteArray(64 * 1024)
                repeat((17L * 1024L * 1024L / chunk.size.toLong()).toInt()) {
                    zos.write(chunk)
                }
                zos.closeEntry()
            }

            val importer = VeneraBackupImporter(RuntimeEnvironment.getApplication(), repo)
            val error = runCatching { importer.inspect(Uri.fromFile(archive)) }.exceptionOrNull()
                ?: throw AssertionError("Expected oversized Venera source entry to be rejected")
            assertTrue(error.message.orEmpty().contains("过大"))
        } finally {
            repo.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun import_existingComicOnlyMergesShelvesAndNeverRebuildsProgress() = runBlocking {
        val root = Files.createTempDirectory("venera_import_existing").toFile()
        val sourcesRoot = File(root, "sources").apply { mkdirs() }
        val imageRoot = File(root, "images").apply { mkdirs() }
        val repo = VeneraSourceRepository(
            sourcesRootDir = sourcesRoot,
            imageCacheRootDir = imageRoot,
            customHttpExecutor = { _, _, _, _ ->
                VeneraHttpResponse(404, emptyMap(), ByteArray(0))
            },
        )
        try {
            repo.installFromScript(
                """
                class DemoSource extends ComicSource {
                    name = "示例书源"
                    key = "demo_source"
                    version = "1.0.0"
                }
                """.trimIndent(),
            )
            val existing = BookEntry(
                id = "existing-web-comic",
                title = "已有漫画",
                author = "作者",
                format = BookFormat.webComic,
                bookDir = File(root, "book").absolutePath,
                sourcePath = "sq-webcomic-book://demo_source/comic-1",
                importedAtMillis = 1L,
                chapters = emptyList(),
                currentChapterIndex = 3,
                currentPage = 7,
                progress = 0.5,
                shelfName = "原有书架",
                extraShelfNames = listOf("第二个书架"),
                remoteComicMeta = RemoteComicMeta(
                    sourceKey = "demo_source",
                    sourceName = "示例书源",
                    comicId = "comic-1",
                ),
            )
            val session = VeneraImportSession(
                preview = VeneraImportPreview(
                    sourceCount = 0,
                    sourceDataCount = 0,
                    folderCount = 1,
                    comicCount = 1,
                    localComicCount = 0,
                    unresolvedComicCount = 0,
                    cookieCount = 0,
                    historyCount = 0,
                    hasAppData = false,
                ),
                sources = emptyList(),
                sourceData = emptyList(),
                folderNames = listOf("Venera 书架"),
                favoriteComics = listOf(
                    VeneraFavoriteComic(
                        id = "comic-1",
                        title = "已有漫画",
                        author = "作者",
                        type = VeneraDartStringHash.hash("demo_source"),
                        tags = emptyList(),
                        coverPath = "",
                        favoriteTime = "",
                        folders = linkedSetOf("Venera 书架"),
                    ),
                ),
                cookies = emptyList(),
                stagingDir = File(root, "staging").apply { mkdirs() },
            )
            val ensuredShelves = mutableListOf<List<String>>()
            val shelfUpdates = mutableListOf<Pair<String, Set<String>>>()
            var upsertCalls = 0

            val result = VeneraBackupImporter(RuntimeEnvironment.getApplication(), repo).import(
                session = session,
                options = VeneraImportOptions(
                    importSources = false,
                    importFavorites = true,
                    importLoginData = false,
                ),
                existingBooks = listOf(existing),
                onEnsureShelves = { ensuredShelves += it },
                onUpdateBookShelves = { bookId, shelves -> shelfUpdates += bookId to shelves },
                onUpsertComic = { _, _ ->
                    upsertCalls++
                    error("Existing comic must not be rebuilt")
                },
                onProgress = {},
            )

            assertEquals(1, result.favoritesExisting)
            assertEquals(0, result.favoritesImported)
            assertEquals(listOf(listOf("Venera 书架")), ensuredShelves)
            assertEquals(1, shelfUpdates.size)
            assertEquals(existing.id, shelfUpdates.single().first)
            assertEquals(
                setOf("原有书架", "第二个书架", "Venera 书架"),
                shelfUpdates.single().second,
            )
            assertEquals(0, upsertCalls)
            assertEquals(3, existing.currentChapterIndex)
            assertEquals(7, existing.currentPage)
            assertEquals(0.5, existing.progress, 0.0)
            session.close()
        } finally {
            repo.close()
            root.deleteRecursively()
        }
    }

    private fun createFavoriteDb(file: File) {
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                """
                CREATE TABLE folder_order (
                    folder_name TEXT PRIMARY KEY,
                    order_value INTEGER
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE folder_sync (
                    folder_name TEXT PRIMARY KEY,
                    source_key TEXT,
                    source_folder TEXT
                )
                """.trimIndent(),
            )
            listOf("稍后阅读", "已完结").forEach { folder ->
                db.execSQL(
                    """
                    CREATE TABLE "$folder" (
                        id TEXT,
                        name TEXT,
                        author TEXT,
                        type INTEGER,
                        tags TEXT,
                        cover_path TEXT,
                        time TEXT,
                        display_order INTEGER,
                        PRIMARY KEY (id, type)
                    )
                    """.trimIndent(),
                )
            }
            db.execSQL(
                "INSERT INTO folder_order(folder_name, order_value) VALUES (?, ?)",
                arrayOf<Any?>("稍后阅读", 1),
            )
            db.execSQL(
                "INSERT INTO folder_order(folder_name, order_value) VALUES (?, ?)",
                arrayOf<Any?>("已完结", 0),
            )

            val sourceType = VeneraDartStringHash.hash("demo_source")
            db.execSQL(
                """
                INSERT INTO "稍后阅读"(id, name, author, type, tags, cover_path, time, display_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "comic-1",
                    "漫画一",
                    "作者甲",
                    sourceType,
                    "奇幻,冒险,",
                    "https://example.com/cover-1.jpg",
                    "2026-01-01 10:00:00",
                    1,
                ),
            )
            db.execSQL(
                """
                INSERT INTO "已完结"(id, name, author, type, tags, cover_path, time, display_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "comic-1",
                    "漫画一",
                    "作者甲",
                    sourceType,
                    "奇幻,冒险",
                    "https://example.com/cover-1.jpg",
                    "2026-01-02 10:00:00",
                    0,
                ),
            )
            db.execSQL(
                """
                INSERT INTO "已完结"(id, name, author, type, tags, cover_path, time, display_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "local-1",
                    "本地漫画",
                    "作者乙",
                    0,
                    "",
                    "/local/cover.jpg",
                    "2026-01-03 10:00:00",
                    1,
                ),
            )
            db.execSQL(
                """
                INSERT INTO "稍后阅读"(id, name, author, type, tags, cover_path, time, display_order)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any?>(
                    "unresolved-1",
                    "缺少书源",
                    "作者丙",
                    VeneraDartStringHash.hash("missing_source"),
                    "悬疑",
                    "https://example.com/unresolved.jpg",
                    "2026-01-04 10:00:00",
                    2,
                ),
            )
        }
    }

    private fun createCookieDb(file: File) {
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                """
                CREATE TABLE cookies (
                    name TEXT NOT NULL,
                    value TEXT NOT NULL,
                    domain TEXT NOT NULL,
                    path TEXT,
                    expires INTEGER,
                    secure INTEGER,
                    httpOnly INTEGER,
                    PRIMARY KEY (name, domain, path)
                )
                """.trimIndent(),
            )
            val now = System.currentTimeMillis()
            db.execSQL(
                "INSERT INTO cookies(name, value, domain, path, expires, secure, httpOnly) VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>("host", "host-value", "example.com", "/", null, 0, 1),
            )
            db.execSQL(
                "INSERT INTO cookies(name, value, domain, path, expires, secure, httpOnly) VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "domain",
                    "domain-value",
                    ".example.com",
                    "/account",
                    now + 60_000L,
                    1,
                    0,
                ),
            )
            db.execSQL(
                "INSERT INTO cookies(name, value, domain, path, expires, secure, httpOnly) VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "expired",
                    "stale",
                    "old.example.com",
                    "/",
                    now - 60_000L,
                    0,
                    0,
                ),
            )
        }
    }

    private fun createHistoryDb(file: File) {
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE history (id TEXT PRIMARY KEY)")
            db.execSQL("INSERT INTO history(id) VALUES (?)", arrayOf("history-1"))
            db.execSQL("INSERT INTO history(id) VALUES (?)", arrayOf("history-2"))
        }
    }

    private fun createArchive(
        archive: File,
        favoriteDb: File,
        cookieDb: File,
        historyDb: File,
    ) {
        ZipOutputStream(FileOutputStream(archive)).use { zos ->
            fun put(name: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }

            put("local_favorite.db", favoriteDb.readBytes())
            put("cookie.db", cookieDb.readBytes())
            put("history.db", historyDb.readBytes())
            put("appdata.json", """{"settings":{"dataVersion":1}}""".toByteArray())
            put(
                "comic_source/demo_source.js",
                """
                class DemoSource extends ComicSource {
                    name = "示例书源"
                    key = "demo_source"
                    version = "1.0.0"
                }
                """.trimIndent().toByteArray(),
            )
            put(
                "comic_source/demo_source.data",
                """{"settings":{"quality":"hd"},"token":"secret","account":"ok"}""".toByteArray(),
            )
            put("comic_source/../evil.js", """key = "evil_source"""".toByteArray())
            put("comic_source/nested/evil.js", """key = "nested_evil"""".toByteArray())
            put("../root_evil.js", """key = "root_evil"""".toByteArray())
        }
    }
}
