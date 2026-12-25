package com.squartor.reader.data

import android.content.Context
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.ui.screens.hasUnseenUpdate
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.CloudSyncProvider
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.S3ProviderPreset
import java.io.File
import java.time.Instant
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class S3CloudSyncBackendTest {

    @Test
    fun sigV4_matchesOfficialAwsS3GetObjectTestVector() {
        // Official AWS S3 Signature Version 4 Test Vector (Example: GET Object with Range header)
        // https://docs.aws.amazon.com/AmazonS3/latest/API/sig-v4-header-based-auth.html
        val headers = S3CompatibleCloudSyncBackend.buildS3SigV4Headers(
            method = "GET",
            hostHeader = "examplebucket.s3.amazonaws.com",
            canonicalUri = "/test.txt",
            canonicalQueryString = "",
            payloadBytes = ByteArray(0),
            accessKeyId = "AKIAIOSFODNN7EXAMPLE",
            secretAccessKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
            region = "us-east-1",
            service = "s3",
            extraHeaders = mapOf("range" to "bytes=0-9"),
            instant = Instant.parse("2013-05-24T00:00:00Z"),
        )
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            headers["x-amz-content-sha256"],
        )
        assertEquals("20130524T000000Z", headers["x-amz-date"])
        assertEquals(
            "AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/20130524/us-east-1/s3/aws4_request, " +
                "SignedHeaders=host;range;x-amz-content-sha256;x-amz-date, " +
                "Signature=f0e8bdb87c964420e857bd35b5d6ed310bd44f0170aba48dd91039c6036bdb41",
            headers["Authorization"],
        )
    }

    @Test
    fun resolveS3Target_supportsCloudflareR2_aliyunOss_tencentCos_andCustomMinio() {
        // 1. Cloudflare R2 (path-style default)
        val r2 = CloudSyncSettings(
            provider = CloudSyncProvider.S3,
            s3Preset = S3ProviderPreset.CLOUDFLARE_R2,
            s3Endpoint = "https://abc123.r2.cloudflarestorage.com/",
            s3Bucket = "my-books",
            s3Region = "auto",
            s3AccessKeyId = "ak",
            s3SecretAccessKey = "sk",
            s3PathPrefix = "SQuartor",
            s3ForcePathStyle = true,
        )
        val r2Target = S3CompatibleCloudSyncBackend.resolveS3Target(r2, BookRepository.SYNC_FILE_NAME)
        assertEquals("abc123.r2.cloudflarestorage.com", r2Target.hostHeader)
        assertEquals("/my-books/SQuartor/squartor-sync-v1.json", r2Target.canonicalUri)
        assertEquals("https://abc123.r2.cloudflarestorage.com/my-books/SQuartor/squartor-sync-v1.json", r2Target.url)

        // 2. Aliyun OSS (virtual-hosted-style default)
        val oss = CloudSyncSettings(
            provider = CloudSyncProvider.S3,
            s3Preset = S3ProviderPreset.ALIYUN_OSS,
            s3Endpoint = "https://oss-cn-hangzhou.aliyuncs.com",
            s3Bucket = "squartor-vault",
            s3Region = "oss-cn-hangzhou",
            s3AccessKeyId = "ak",
            s3SecretAccessKey = "sk",
            s3PathPrefix = "SQuartor",
            s3ForcePathStyle = false,
        )
        val ossTarget = S3CompatibleCloudSyncBackend.resolveS3Target(oss, BookRepository.SYNC_FILE_NAME)
        assertEquals("squartor-vault.oss-cn-hangzhou.aliyuncs.com", ossTarget.hostHeader)
        assertEquals("/SQuartor/squartor-sync-v1.json", ossTarget.canonicalUri)
        assertEquals("https://squartor-vault.oss-cn-hangzhou.aliyuncs.com/SQuartor/squartor-sync-v1.json", ossTarget.url)

        // 2b. Double-bucket guard when user already pasted bucket-prefixed OSS host
        val ossBucketInHost = oss.copy(s3Endpoint = "https://squartor-vault.oss-cn-hangzhou.aliyuncs.com")
        val ossNoDouble = S3CompatibleCloudSyncBackend.resolveS3Target(ossBucketInHost, BookRepository.SYNC_FILE_NAME)
        assertEquals("squartor-vault.oss-cn-hangzhou.aliyuncs.com", ossNoDouble.hostHeader)
        assertEquals("https://squartor-vault.oss-cn-hangzhou.aliyuncs.com/SQuartor/squartor-sync-v1.json", ossNoDouble.url)

        // 3. Custom MinIO with non-default port + CJK prefix encoding
        val minio = CloudSyncSettings(
            provider = CloudSyncProvider.S3,
            s3Preset = S3ProviderPreset.CUSTOM,
            s3Endpoint = "http://192.168.1.10:9000",
            s3Bucket = "books",
            s3Region = "us-east-1",
            s3AccessKeyId = "minio",
            s3SecretAccessKey = "secret",
            s3PathPrefix = "书库 备份",
            s3ForcePathStyle = true,
        )
        val minioTarget = S3CompatibleCloudSyncBackend.resolveS3Target(minio, "squartor-sync-v1.json")
        assertEquals("192.168.1.10:9000", minioTarget.hostHeader)
        assertEquals("/books/%E4%B9%A6%E5%BA%93%20%E5%A4%87%E4%BB%BD/squartor-sync-v1.json", minioTarget.canonicalUri)
    }

    @Test
    fun cloudSyncSettings_legacyWebDavBackwardsCompatibleAndS3RoundTripsEncrypted() {
        // Legacy WebDAV JSON (without provider or s3 fields) must parse cleanly as WEBDAV
        val legacyJson = JSONObject().apply {
            put("enabled", true)
            put("endpoint", "https://dav.jianguoyun.com/dav/")
            put("username", "user@example.com")
            put("password", "app-pass")
            put("autoDownloadOnStartup", true)
        }
        val legacy = CloudSyncSettings.fromJson(legacyJson)
        assertEquals(CloudSyncProvider.WEBDAV, legacy.provider)
        assertTrue(legacy.configured)
        assertEquals("WebDAV", legacy.activeProviderDisplayName)

        // S3 settings persist & round-trip cleanly through BookRepository (encrypting secrets)
        val context = RuntimeEnvironment.getApplication()
        val repo = BookRepository(context)
        val s3 = CloudSyncSettings(
            enabled = true,
            provider = CloudSyncProvider.S3,
            endpoint = "https://dav.example.com/dav/",
            username = "dav-user",
            password = "dav-password",
            s3Preset = S3ProviderPreset.CLOUDFLARE_R2,
            s3Endpoint = "https://acct99.r2.cloudflarestorage.com",
            s3Bucket = "squartor-r2",
            s3Region = "auto",
            s3AccessKeyId = "r2-access-key",
            s3SecretAccessKey = "r2-super-secret-key",
            s3PathPrefix = "SQuartor",
            s3ForcePathStyle = true,
            autoDownloadOnStartup = true,
            syncBookFiles = false,
            syncBookFilesWifiOnly = true,
            syncBookFilesMaxSizeMb = 150,
        )
        assertTrue(s3.configured)
        assertEquals("Cloudflare R2", s3.activeProviderDisplayName)
        repo.saveCloudSyncSettings(s3)
        val reloaded = repo.loadCloudSyncSettings()
        assertEquals(CloudSyncProvider.S3, reloaded.provider)
        assertEquals(S3ProviderPreset.CLOUDFLARE_R2, reloaded.s3Preset)
        assertEquals("https://acct99.r2.cloudflarestorage.com", reloaded.s3Endpoint)
        assertEquals("squartor-r2", reloaded.s3Bucket)
        assertEquals("auto", reloaded.s3Region)
        assertEquals("r2-access-key", reloaded.s3AccessKeyId)
        assertEquals("r2-super-secret-key", reloaded.s3SecretAccessKey)
        assertEquals("dav-password", reloaded.password)
        assertTrue(reloaded.s3ForcePathStyle)

        // Switching to unconfigured S3 reports configured=false and S3-specific hint
        val incompleteS3 = CloudSyncSettings(provider = CloudSyncProvider.S3, s3Endpoint = "https://x.r2.cloudflarestorage.com")
        assertFalse(incompleteS3.configured)
        assertTrue(incompleteS3.missingConfigHint.contains("S3"))
    }

    @Test
    fun s3ErrorParser_mapsCommonXmlErrorsToActionableChineseDiagnostics() {
        val sigErr = S3CompatibleCloudSyncBackend.buildS3HttpException(
            403,
            "<Error><Code>SignatureDoesNotMatch</Code><Message>bad sig</Message></Error>",
            "连接测试失败",
        )
        assertTrue(sigErr.message!!.contains("签名校验失败"))

        val ossPathErr = S3CompatibleCloudSyncBackend.buildS3HttpException(
            403,
            "<Error><Code>SecondLevelDomainForbidden</Code></Error>",
            "连接测试失败",
        )
        assertTrue(ossPathErr.message!!.contains("Path-Style"))

        val bucketErr = S3CompatibleCloudSyncBackend.buildS3HttpException(
            404,
            "<Error><Code>NoSuchBucket</Code></Error>",
            "连接测试失败",
        )
        assertTrue(bucketErr.message!!.contains("存储桶不存在"))
    }

    @Test
    fun normalizeStrongEtagForIfMatch_rejectsWeakEtagsAndNormalizesQuotes() {
        assertNull(normalizeStrongEtagForIfMatch(null))
        assertNull(normalizeStrongEtagForIfMatch("   "))
        assertNull(normalizeStrongEtagForIfMatch("W/\"abc123\""))
        assertNull(normalizeStrongEtagForIfMatch("w/\"abc123\""))
        assertEquals("\"abc123\"", normalizeStrongEtagForIfMatch("\"abc123\""))
        assertEquals("\"abc123\"", normalizeStrongEtagForIfMatch("abc123"))
        assertEquals("*", normalizeStrongEtagForIfMatch("*"))
    }

    @Test
    fun s3Backend_sendsIdentityAcceptEncodingOnGetAndDropsWeakIfMatchOnPut() {
        val capturedRequests = mutableListOf<okhttp3.Request>()
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedRequests.add(req)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("ETag", "\"strongmd5\"")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val settings = CloudSyncSettings(
            enabled = true,
            provider = CloudSyncProvider.S3,
            s3Preset = S3ProviderPreset.CLOUDFLARE_R2,
            s3Endpoint = "https://acct.r2.cloudflarestorage.com",
            s3Bucket = "sync-bucket",
            s3Region = "auto",
            s3AccessKeyId = "ak",
            s3SecretAccessKey = "sk",
            s3PathPrefix = "SQuartor",
            s3ForcePathStyle = true,
        )
        val backend = S3CompatibleCloudSyncBackend(settings, client = mockClient, transferClient = mockClient)

        backend.getObject(BookRepository.SYNC_FILE_NAME)
        assertEquals("identity", capturedRequests.last().header("Accept-Encoding"))

        // Weak ETag must NEVER be sent in If-Match (prevents Cloudflare R2 HTTP 412 loop)
        backend.putObject(
            relativePath = BookRepository.SYNC_FILE_NAME,
            bytes = "{}".toByteArray(),
            contentType = "application/json",
            ifMatchEtag = "W/\"deadbeef\"",
        )
        assertNull(capturedRequests.last().header("If-Match"))

        // Strong ETag must be preserved and quoted properly
        backend.putObject(
            relativePath = BookRepository.SYNC_FILE_NAME,
            bytes = "{}".toByteArray(),
            contentType = "application/json",
            ifMatchEtag = "deadbeef",
        )
        assertEquals("\"deadbeef\"", capturedRequests.last().header("If-Match"))
        assertTrue(capturedRequests.last().header("Authorization")!!.contains("if-match"))
    }

    @Test
    fun cloudBookFileSync_reconstructsCloudOnlyBookAndPropagatesBlobKeysAcrossDevices() {
        val context = RuntimeEnvironment.getApplication()
        val repo = BookRepository(context)
        val sha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val uploadedBook = BookEntry(
            id = "book-cloud-1",
            title = "云端轻小说",
            author = "测试作者",
            format = BookFormat.epub,
            bookDir = "",
            sourcePath = "/tmp/novel.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = emptyList(),
            currentChapterIndex = 4,
            currentPage = 12,
            pageCount = 24,
            progress = 0.42,
            lastReadAtMillis = 1_700_000_500_000L,
            shelfName = "轻小说",
            fileSizeBytes = 2_400_000L,
            sourceSha256 = sha,
            cloudBlobKey = CloudBookFileSyncManager.cloudBlobKeyFor(sha, BookFormat.epub),
            cloudCoverKey = CloudBookFileSyncManager.cloudCoverKeyFor(sha),
            bookmarks = listOf(
                BookBookmark(
                    id = "bm-1",
                    chapterIndex = 4,
                    page = 12,
                    pageCount = 24,
                    progress = 0.42,
                    createdAtMillis = 1_700_000_400_000L,
                    snippet = "关键段落",
                ),
            ),
        )
        val nonUploadedLocalBook = BookEntry(
            id = "book-local-only-2",
            title = "仅本地未上云",
            author = "作者二",
            format = BookFormat.txt,
            bookDir = "",
            sourcePath = "/tmp/local.txt",
            importedAtMillis = 1_700_000_000_000L,
            chapters = emptyList(),
            progress = 0.15,
            fileSizeBytes = 120_000L,
        )
        val payload = repo.buildCloudSyncPayload(
            books = listOf(uploadedBook, nonUploadedLocalBook),
            shelves = listOf("轻小说"),
            readingStats = mapOf(uploadedBook.id to mapOf("2026-12-25" to 600)),
        )

        // Device B (fresh device): uploaded book becomes a cloud-only shelf book immediately;
        // non-uploaded book remains staged in unmatchedRemoteLocalBooks for future backfill.
        val mergeOnDeviceB = repo.mergeCloudSyncPayload(
            payload = payload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        assertEquals(1, mergeOnDeviceB.books.size)
        val cloudBook = mergeOnDeviceB.books.first()
        assertTrue(cloudBook.isCloudOnly)
        assertEquals("books/$sha.epub", cloudBook.cloudBlobKey)
        assertEquals("covers/$sha.jpg", cloudBook.cloudCoverKey)
        assertEquals(0.42, cloudBook.progress, 0.001)
        assertEquals("轻小说", cloudBook.shelfName)
        assertEquals(1, cloudBook.bookmarks.size)
        assertTrue(cloudBook.id in mergeOnDeviceB.addedCloudOnlyBookIds)
        assertEquals(600, mergeOnDeviceB.readingStats[cloudBook.id]?.get("2026-12-25"))
        assertEquals(1, mergeOnDeviceB.unmatchedRemoteLocalBooks.size)

        // Device C (already has local copy without cloudBlobKey): inherits cloudBlobKey without flipping to cloud-only
        val existingLocalOnC = uploadedBook.copy(
            id = "local-c-id",
            cloudBlobKey = null,
            cloudCoverKey = null,
            isCloudOnly = false,
            progress = 0.20,
            lastReadAtMillis = 1_700_000_100_000L,
        )
        val mergeOnDeviceC = repo.mergeCloudSyncPayload(
            payload = payload,
            localBooks = listOf(existingLocalOnC),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        val mergedC = mergeOnDeviceC.books.first { it.id == "local-c-id" }
        assertFalse(mergedC.isCloudOnly)
        assertEquals("books/$sha.epub", mergedC.cloudBlobKey)
        assertEquals("covers/$sha.jpg", mergedC.cloudCoverKey)
        assertEquals(0.42, mergedC.progress, 0.001)
    }

    @Test
    fun cloudBookFileSync_uploadDedupEvictAndHydrateEndToEnd() {
        val context = RuntimeEnvironment.getApplication()
        val repo = BookRepository(context)
        val sourceTxt = File(context.cacheDir, "phase2b_sample.txt").apply {
            writeText("第一章 起程\n\n这是 Phase 2B 云端书籍文件同步端到端测试正文内容。\n", Charsets.UTF_8)
        }
        val imported = repo.importBookFile(sourceTxt)
        assertNotNull(imported)
        val coverFile = File(imported!!.bookDir, "custom_cover_test.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        }
        val bookWithState = imported.copy(
            coverPath = coverFile.absolutePath,
            progress = 0.65,
            currentChapterIndex = 0,
            currentPage = 3,
            pageCount = 5,
            shelfName = "收藏",
            bookmarks = listOf(
                BookBookmark(
                    id = "bm-e2e",
                    chapterIndex = 0,
                    page = 3,
                    pageCount = 5,
                    progress = 0.65,
                    createdAtMillis = 1_700_000_100_000L,
                    snippet = "测试书签",
                ),
            ),
        )

        val storage = LinkedHashMap<String, ByteArray>()
        var putFileCalls = 0
        val fakeBackend = object : CloudSyncBackend {
            override val providerLabel: String = "FakeS3"
            override fun testConnection(): CloudConnectionTestResult = CloudConnectionTestResult(true, "ok")
            override fun headObject(relativePath: String): CloudObjectHead {
                val data = storage[relativePath]
                return if (data != null) CloudObjectHead(true, data.size.toLong(), "\"etag\"") else CloudObjectHead(false)
            }
            override fun getObject(relativePath: String): CloudObjectDownload? =
                storage[relativePath]?.let { CloudObjectDownload(it, "\"etag\"") }
            override fun putObject(relativePath: String, bytes: ByteArray, contentType: String, ifMatchEtag: String?): String {
                storage[relativePath] = bytes.copyOf()
                return "\"etag\""
            }
            override fun putFile(
                relativePath: String,
                file: File,
                contentType: String,
                onProgress: ((Long, Long) -> Unit)?,
            ): String {
                putFileCalls++
                val bytes = file.readBytes()
                storage[relativePath] = bytes
                onProgress?.invoke(bytes.size.toLong(), bytes.size.toLong())
                return "\"etag\""
            }
            override fun getFile(
                relativePath: String,
                destFile: File,
                onProgress: ((Long, Long) -> Unit)?,
            ): Boolean {
                val data = storage[relativePath] ?: return false
                destFile.parentFile?.mkdirs()
                destFile.writeBytes(data)
                onProgress?.invoke(data.size.toLong(), data.size.toLong())
                return true
            }
            override fun deleteObject(relativePath: String): Boolean = storage.remove(relativePath) != null
        }

        val settings = CloudSyncSettings(
            enabled = true,
            provider = CloudSyncProvider.S3,
            s3Endpoint = "https://acct.r2.cloudflarestorage.com",
            s3Bucket = "b",
            s3AccessKeyId = "ak",
            s3SecretAccessKey = "sk",
            syncBookFiles = true,
            syncBookFilesMaxSizeMb = 150,
        )

        // 1. First upload streams book + cover
        val firstUpload = CloudBookFileSyncManager.uploadBookFile(repo, settings, bookWithState, backend = fakeBackend)
        assertFalse(firstUpload.deduplicated)
        assertEquals(1, putFileCalls)
        assertTrue(storage.containsKey(firstUpload.cloudBlobKey))
        assertNotNull(firstUpload.cloudCoverKey)
        assertTrue(storage.containsKey(firstUpload.cloudCoverKey!!))

        // 2. Second upload deduplicates via HEAD without re-uploading binary
        val secondUpload = CloudBookFileSyncManager.uploadBookFile(repo, settings, bookWithState, backend = fakeBackend)
        assertTrue(secondUpload.deduplicated)
        assertEquals(1, putFileCalls)

        // 3. Evict local binary -> heavy file removed, cover preserved, isCloudOnly = true
        val uploadedBook = bookWithState.copy(
            sourceSha256 = firstUpload.sha256,
            cloudBlobKey = firstUpload.cloudBlobKey,
            cloudCoverKey = firstUpload.cloudCoverKey,
        )
        repo.evictLocalBookFilesKeepingCover(uploadedBook)
        assertFalse(File(uploadedBook.bookDir, uploadedBook.format.managedFileName()).exists())
        assertTrue(coverFile.exists())
        val cloudOnlyBook = uploadedBook.copy(sourcePath = "", chapters = emptyList(), isCloudOnly = true)

        // 4. Auto-upload filter respects size cap, cloud-only, and already-uploaded states
        assertFalse(CloudBookFileSyncManager.isEligibleForAutoUpload(cloudOnlyBook, settings))
        assertFalse(CloudBookFileSyncManager.isEligibleForAutoUpload(uploadedBook, settings))
        assertTrue(CloudBookFileSyncManager.isEligibleForAutoUpload(bookWithState.copy(fileSizeBytes = 10_000_000L), settings))
        assertFalse(CloudBookFileSyncManager.isEligibleForAutoUpload(bookWithState.copy(fileSizeBytes = 200L * 1024 * 1024), settings))

        // 5. On-demand download & local hydration restores binary & preserves all user reading state
        val hydrated = CloudBookFileSyncManager.downloadCloudBookAndHydrate(repo, settings, cloudOnlyBook, backend = fakeBackend)
        assertFalse(hydrated.isCloudOnly)
        assertEquals(bookWithState.id, hydrated.id)
        assertEquals(0.65, hydrated.progress, 0.001)
        assertEquals("收藏", hydrated.shelfName)
        assertEquals(1, hydrated.bookmarks.size)
        assertEquals(firstUpload.cloudBlobKey, hydrated.cloudBlobKey)
        assertTrue(File(hydrated.sourcePath).exists())
        assertTrue(hydrated.chapters.isNotEmpty())
        assertEquals(coverFile.absolutePath, hydrated.coverPath)
    }

    @Test
    fun onlineBrowsePrefsPerFieldLwwAndUpdateSeenWatermarksSyncCorrectly() {
        val context = RuntimeEnvironment.getApplication()
        val browsePrefs = context.getSharedPreferences("squartor_online_browse_prefs", Context.MODE_PRIVATE)
        browsePrefs.edit().clear().commit()
        val histPrefs = context.getSharedPreferences("squartor_online_search_history", Context.MODE_PRIVATE)
        histPrefs.edit().clear().commit()
        val updatesPrefs = context.getSharedPreferences("squartor_comic_updates_v1", Context.MODE_PRIVATE)
        updatesPrefs.edit().clear().commit()

        // Device B has a newer ReadingStyle timestamp, but never touched online browse viewMode/browseFlow.
        // Remote payload has older payload timestamp than local style, yet viewMode=List & browseFlow=Paged must still apply!
        val remotePrefsJson = org.json.JSONObject().apply {
            put("browseMode", com.squartor.reader.ui.screens.OnlineBrowseMode.LightNovel.name)
            put("viewMode", com.squartor.reader.ui.screens.OnlineComicViewMode.List.name)
            put("browseFlow", com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged.name)
            put("comicSourceKey", "demo_comic_src")
            put("novelSourceUrl", "https://example.invalid/novel")
            put("searchHistory", org.json.JSONArray(listOf("魔女之旅")))
            put(
                "fieldTimestamps",
                org.json.JSONObject().apply {
                    put("browseMode", 2_000L)
                    put("viewMode", 2_000L)
                    put("browseFlow", 2_000L)
                    put("comicSourceKey", 2_000L)
                    put("novelSourceUrl", 2_000L)
                    put("searchHistory", 2_000L)
                },
            )
        }
        val payload = BookRepositoryPersistence.buildCloudSyncPayload(
            books = emptyList(),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = 2_000L,
            onlineBrowsePrefs = remotePrefsJson,
            comicUpdatesSeenWatermarks = org.json.JSONObject().apply {
                put("book_comic_1", 42)
            },
        )
        val mergeRes = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = payload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localStyleUpdatedAtMillis = 9_999_999L,
            preferRemoteSettings = false,
        )
        assertTrue(mergeRes.shouldApplyOnlineBrowsePrefs)
        assertNotNull(mergeRes.onlineBrowsePrefs)
        assertEquals(42, mergeRes.comicUpdatesSeenWatermarks?.optInt("book_comic_1", 0))

        val busBefore = com.squartor.reader.ui.screens.OnlineBrowsePrefsSyncBus.version.value
        val changed = com.squartor.reader.ui.state.importOnlineBrowsePrefsJson(
            context = context,
            prefsObj = mergeRes.onlineBrowsePrefs,
            preferRemote = false,
            fallbackRemoteUpdatedAtMillis = mergeRes.remotePayloadUpdatedAtMillis,
        )
        assertTrue(changed)
        assertEquals(busBefore + 1L, com.squartor.reader.ui.screens.OnlineBrowsePrefsSyncBus.version.value)
        assertEquals(
            com.squartor.reader.ui.screens.OnlineComicViewMode.List,
            com.squartor.reader.ui.screens.loadSavedOnlineViewMode(context),
        )
        assertEquals(
            com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged,
            com.squartor.reader.ui.screens.loadSavedOnlineFeedBrowseFlow(context),
        )
        assertEquals("demo_comic_src", com.squartor.reader.ui.screens.loadSavedComicSourceKey(context))
        assertEquals("https://example.invalid/novel", com.squartor.reader.ui.screens.loadSavedNovelSourceUrl(context))

        // Device B locally updates ONLY browseFlow at t=5000 -> older remote t=2000 must NOT clobber browseFlow,
        // while a newer remote viewMode at t=6000 DOES update viewMode!
        com.squartor.reader.ui.screens.saveOnlineFeedBrowseFlow(
            context = context,
            flow = com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.ContinuousScroll,
            updatedAtMillis = 5_000L,
            fromCloudSync = true,
        )
        val mixedRemote = org.json.JSONObject().apply {
            put("viewMode", com.squartor.reader.ui.screens.OnlineComicViewMode.Grid3.name)
            put("browseFlow", com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.Paged.name)
            put(
                "fieldTimestamps",
                org.json.JSONObject().apply {
                    put("viewMode", 6_000L)
                    put("browseFlow", 2_000L)
                },
            )
        }
        val mixedChanged = com.squartor.reader.ui.state.importOnlineBrowsePrefsJson(
            context = context,
            prefsObj = mixedRemote,
            preferRemote = false,
            fallbackRemoteUpdatedAtMillis = 6_000L,
        )
        assertTrue(mixedChanged)
        assertEquals(
            com.squartor.reader.ui.screens.OnlineComicViewMode.Grid3,
            com.squartor.reader.ui.screens.loadSavedOnlineViewMode(context),
        )
        assertEquals(
            com.squartor.reader.ui.screens.OnlineFeedBrowseFlow.ContinuousScroll,
            com.squartor.reader.ui.screens.loadSavedOnlineFeedBrowseFlow(context),
        )

        // Update seen watermarks merge via max(local, remote) and suppress unseen badge once seen remotely
        com.squartor.reader.ui.screens.OnlineComicUpdateStore.saveRecord(
            context,
            com.squartor.reader.ui.screens.OnlineComicUpdateRecord(
                bookId = "book_comic_1",
                newChapters = 2,
                remoteChapterCount = 42,
                latestChapterTitle = "第42话",
                checkedAtMillis = 1_000L,
                syncedChapterCount = 40,
                seenRemoteChapterCount = 40,
            ),
        )
        val wmChanged = com.squartor.reader.ui.screens.OnlineComicUpdateStore.importCloudSyncSeenWatermarksJson(
            context,
            mergeRes.comicUpdatesSeenWatermarks,
        )
        assertTrue(wmChanged)
        val exportedWm = com.squartor.reader.ui.screens.OnlineComicUpdateStore.exportCloudSyncSeenWatermarksJson(context)
        assertEquals(42, exportedWm.optInt("book_comic_1", 0))
        val recAfter = com.squartor.reader.ui.screens.OnlineComicUpdateStore.loadAll(context)["book_comic_1"]
        assertNotNull(recAfter)
        assertFalse("Remote seen watermark=42 must clear unseen badge for remoteCount=42", recAfter!!.hasUnseenUpdate())
    }

    @Test
    fun s3ListObjectsV2AndWebDavPropfind_parseKeysSizesTimestampsAndPagination() {
        val settings = CloudSyncSettings(
            enabled = true,
            provider = CloudSyncProvider.S3,
            s3Preset = S3ProviderPreset.CLOUDFLARE_R2,
            s3Endpoint = "https://acct.r2.cloudflarestorage.com",
            s3Bucket = "my-bucket",
            s3Region = "auto",
            s3AccessKeyId = "ak",
            s3SecretAccessKey = "sk",
            s3PathPrefix = "SQuartor",
            s3ForcePathStyle = true,
        )
        val target = S3CompatibleCloudSyncBackend.resolveS3ListTarget(
            settings = settings,
            prefix = "books/",
            continuationToken = "tok+1/2=",
            maxKeys = 500,
        )
        assertEquals("/my-bucket", target.canonicalUri)
        assertEquals(
            "continuation-token=tok%2B1%2F2%3D&list-type=2&max-keys=500&prefix=SQuartor%2Fbooks%2F",
            target.canonicalQueryString,
        )

        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/">
              <Name>my-bucket</Name>
              <IsTruncated>true</IsTruncated>
              <NextContinuationToken>next-page-token-42</NextContinuationToken>
              <Contents>
                <Key>SQuartor/books/</Key>
                <Size>0</Size>
                <LastModified>2026-12-25T08:00:00.000Z</LastModified>
              </Contents>
              <Contents>
                <Key>SQuartor/books/abc123.epub</Key>
                <Size>1048576</Size>
                <LastModified>2026-12-25T08:00:00.000Z</LastModified>
              </Contents>
              <Contents>
                <Key>OtherPrefix/ignore.epub</Key>
                <Size>999</Size>
              </Contents>
            </ListBucketResult>
        """.trimIndent()
        val page = S3CompatibleCloudSyncBackend.parseS3ListObjectsV2Xml(xml, stripPrefix = "SQuartor")
        assertTrue(page.isTruncated)
        assertEquals("next-page-token-42", page.nextContinuationToken)
        assertEquals(1, page.objects.size)
        assertEquals("books/abc123.epub", page.objects[0].relativePath)
        assertEquals(1048576L, page.objects[0].sizeBytes)
        assertNotNull(page.objects[0].lastModifiedMillis)

        val davXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/SQuartor/fonts/</d:href>
                <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/SQuartor/fonts/my%20font.ttf</d:href>
                <d:propstat>
                  <d:prop>
                    <d:getcontentlength>524288</d:getcontentlength>
                    <d:getlastmodified>Fri, 25 Dec 2026 08:00:00 GMT</d:getlastmodified>
                    <d:resourcetype/>
                  </d:prop>
                </d:propstat>
              </d:response>
            </d:multistatus>
        """.trimIndent()
        val davItems = WebDavCloudSyncBackend.parseWebDavPropfindXml(davXml, baseFolderPath = "/dav/SQuartor/")
        assertEquals(1, davItems.size)
        assertEquals("fonts/my font.ttf", davItems[0].relativePath)
        assertEquals(524288L, davItems[0].sizeBytes)
        assertNotNull(davItems[0].lastModifiedMillis)
    }

    @Test
    fun phase2C_customEditedCovers_syncForLocalAndOnlineBooksWithUniqueCacheKeys() {
        val context = RuntimeEnvironment.getApplication()
        val tempRoot = File(context.cacheDir, "phase2c_covers_${System.nanoTime()}").apply { mkdirs() }
        val storage = LinkedHashMap<String, ByteArray>()
        val backend = object : CloudSyncBackend {
            override val providerLabel: String = "FakeS3"
            override fun testConnection(): CloudConnectionTestResult = CloudConnectionTestResult(true, "ok")
            override fun headObject(relativePath: String): CloudObjectHead =
                storage[relativePath]?.let { CloudObjectHead(true, it.size.toLong()) } ?: CloudObjectHead(false)
            override fun getObject(relativePath: String): CloudObjectDownload? =
                storage[relativePath]?.let { CloudObjectDownload(it) }
            override fun putObject(relativePath: String, bytes: ByteArray, contentType: String, ifMatchEtag: String?): String {
                storage[relativePath] = bytes.copyOf()
                return "\"etag\""
            }
            override fun putFile(relativePath: String, file: File, contentType: String, onProgress: ((Long, Long) -> Unit)?): String {
                storage[relativePath] = file.readBytes()
                return "\"etag\""
            }
            override fun getFile(relativePath: String, destFile: File, onProgress: ((Long, Long) -> Unit)?): Boolean {
                val bytes = storage[relativePath] ?: return false
                destFile.parentFile?.mkdirs()
                destFile.writeBytes(bytes)
                return true
            }
            override fun deleteObject(relativePath: String): Boolean = storage.remove(relativePath) != null
        }
        val settings = CloudSyncSettings(
            enabled = true,
            provider = CloudSyncProvider.S3,
            s3Endpoint = "https://acct.r2.cloudflarestorage.com",
            s3Bucket = "b",
            s3AccessKeyId = "ak",
            s3SecretAccessKey = "sk",
        )

        val coverV1 = File(tempRoot, "custom_cover_v1.png").apply {
            val bmp = android.graphics.Bitmap.createBitmap(16, 24, android.graphics.Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.RED)
            outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        val coverV2 = File(tempRoot, "custom_cover_v2.png").apply {
            val bmp = android.graphics.Bitmap.createBitmap(24, 36, android.graphics.Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.BLUE)
            outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        val keyV1 = CloudAssetsSyncManager.uploadCustomCoverIfNeeded(settings, coverV1.absolutePath, backend = backend)
        assertNotNull(keyV1)
        assertTrue(CloudAssetsSyncManager.isCustomCloudCoverKey(keyV1))

        val onlineComic = BookEntry(
            id = "online-comic-cover-test",
            title = "测试在线漫",
            author = "作者A",
            format = BookFormat.webComic,
            bookDir = File(tempRoot, "online_book").apply { mkdirs() }.absolutePath,
            sourcePath = "webcomic://src/1001",
            importedAtMillis = 1_000L,
            chapters = emptyList(),
            coverPath = coverV1.absolutePath,
            metaUpdatedAtMillis = 2_000L,
            cloudCoverKey = keyV1,
            remoteComicMeta = com.squartor.reader.comic.RemoteComicMeta(
                sourceKey = "src",
                sourceName = "DemoSrc",
                comicId = "1001",
                coverUrl = "https://example.invalid/default.jpg",
            ),
        )
        val payload = BookRepositoryPersistence.buildCloudSyncPayload(
            books = listOf(onlineComic),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = 2_000L,
        )
        val serializedBook = payload.getJSONArray("books").getJSONObject(0)
        assertEquals(keyV1, serializedBook.optString("cloudCoverKey"))
        assertFalse("Should omit base64 bloat once custom cloud cover blob is uploaded", serializedBook.has("customCoverJpegBase64"))

        // Reconstruct online book on Device B -> preserves cloudCoverKey & marks updatedCustomCoverBookIds
        val mergeB = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = payload,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            booksRootDirForOnline = File(tempRoot, "deviceB_books").apply { mkdirs() },
        )
        val bookB = mergeB.books.first { it.id == onlineComic.id }
        assertEquals(keyV1, bookB.cloudCoverKey)
        assertTrue(onlineComic.id in mergeB.updatedCustomCoverBookIds)

        val dlPath1 = CloudAssetsSyncManager.downloadCustomCloudCover(
            booksRootDir = File(tempRoot, "deviceB_books"),
            book = bookB,
            coverKey = keyV1!!,
            backend = backend,
        )
        assertNotNull(dlPath1)
        assertTrue(File(dlPath1!!).exists())
        assertTrue(with(BookRepositoryPersistence) { isUserEditedCustomCoverPath(dlPath1) })

        // Edit cover a SECOND time on Device A -> Device B receives new key, downloads to new unique filename & cleans old
        val keyV2 = CloudAssetsSyncManager.uploadCustomCoverIfNeeded(settings, coverV2.absolutePath, backend = backend)
        assertNotNull(keyV2)
        assertTrue(keyV2 != keyV1)
        val payloadV2 = BookRepositoryPersistence.buildCloudSyncPayload(
            books = listOf(onlineComic.copy(coverPath = coverV2.absolutePath, cloudCoverKey = keyV2, metaUpdatedAtMillis = 5_000L)),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = 5_000L,
        )
        val mergeB2 = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = payloadV2,
            localBooks = listOf(bookB.copy(coverPath = dlPath1)),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            booksRootDirForOnline = File(tempRoot, "deviceB_books"),
        )
        val bookB2 = mergeB2.books.first { it.id == onlineComic.id }
        assertEquals(keyV2, bookB2.cloudCoverKey)
        assertTrue(onlineComic.id in mergeB2.updatedCustomCoverBookIds)
        val dlPath2 = CloudAssetsSyncManager.downloadCustomCloudCover(
            booksRootDir = File(tempRoot, "deviceB_books"),
            book = bookB2,
            coverKey = keyV2!!,
            backend = backend,
        )
        assertNotNull(dlPath2)
        assertTrue("Second custom cover edit must produce distinct coverPath to bust caches", dlPath2 != dlPath1)
        assertTrue(File(dlPath2!!).exists())
        assertFalse("Old downloaded custom cover file should be cleaned up", File(dlPath1).exists())
    }

    @Test
    fun phase2C_customFontsSync_canonicalZipZipSlipActiveFontLwwAndTombstones() {
        val context = RuntimeEnvironment.getApplication()
        val tempRoot = File(context.cacheDir, "phase2c_fonts_${System.nanoTime()}").apply { mkdirs() }
        val storage = LinkedHashMap<String, ByteArray>()
        val backend = object : CloudSyncBackend {
            override val providerLabel: String = "FakeS3"
            override fun testConnection(): CloudConnectionTestResult = CloudConnectionTestResult(true, "ok")
            override fun headObject(relativePath: String): CloudObjectHead =
                storage[relativePath]?.let { CloudObjectHead(true, it.size.toLong()) } ?: CloudObjectHead(false)
            override fun getObject(relativePath: String): CloudObjectDownload? =
                storage[relativePath]?.let { CloudObjectDownload(it) }
            override fun putObject(relativePath: String, bytes: ByteArray, contentType: String, ifMatchEtag: String?): String {
                storage[relativePath] = bytes.copyOf()
                return "\"etag\""
            }
            override fun putFile(relativePath: String, file: File, contentType: String, onProgress: ((Long, Long) -> Unit)?): String {
                storage[relativePath] = file.readBytes()
                return "\"etag\""
            }
            override fun getFile(relativePath: String, destFile: File, onProgress: ((Long, Long) -> Unit)?): Boolean {
                val bytes = storage[relativePath] ?: return false
                destFile.parentFile?.mkdirs()
                destFile.writeBytes(bytes)
                return true
            }
            override fun deleteObject(relativePath: String): Boolean = storage.remove(relativePath) != null
        }

        // 1. Canonical ZIP determinism across identical multi-weight font directories with different mtimes
        val dirA = File(tempRoot, "familyA").apply { mkdirs() }
        val dirB = File(tempRoot, "familyB").apply { mkdirs() }
        File(dirA, "w400.ttf").apply { writeBytes("REGULAR-FONT-BYTES".toByteArray()); setLastModified(1_000_000L) }
        File(dirA, "w700.ttf").apply { writeBytes("BOLD-FONT-BYTES".toByteArray()); setLastModified(2_000_000L) }
        File(dirB, "w700.ttf").apply { writeBytes("BOLD-FONT-BYTES".toByteArray()); setLastModified(9_000_000L) }
        File(dirB, "w400.ttf").apply { writeBytes("REGULAR-FONT-BYTES".toByteArray()); setLastModified(8_000_000L) }

        val fontA = com.squartor.reader.model.ImportedFont(name = "MiSans", path = dirA.absolutePath, importedAtMillis = 3_000L)
        val fontB = com.squartor.reader.model.ImportedFont(name = "MiSans", path = dirB.absolutePath, importedAtMillis = 4_000L)
        val upA = CloudAssetsSyncManager.uploadFontToCloud(tempRoot, fontA, backend)
        val upB = CloudAssetsSyncManager.uploadFontToCloud(tempRoot, fontB, backend)
        assertNotNull(upA)
        assertNotNull(upB)
        assertEquals("Identical font directories must produce identical SHA-256 cloudKey", upA!!.cloudKey, upB!!.cloudKey)
        assertTrue(upB.deduplicated)
        assertTrue(upA.isDirectory)

        // 2. Round-trip download & extraction on Device B
        val deviceBFontsDir = File(tempRoot, "deviceB_fonts").apply { mkdirs() }
        val meta = CloudSyncedFontMeta(name = "MiSans", cloudKey = upA.cloudKey, isDirectory = true, importedAtMillis = 3_000L)
        val downloaded = CloudAssetsSyncManager.downloadFontFromCloud(deviceBFontsDir, tempRoot, meta, backend)
        assertNotNull(downloaded)
        assertTrue(File(downloaded!!.path, "w400.ttf").isFile)
        assertTrue(File(downloaded.path, "w700.ttf").isFile)

        // 3. Zip-Slip protection rejects malicious archive entries
        val evilZip = File(tempRoot, "evil.zip")
        java.util.zip.ZipOutputStream(evilZip.outputStream()).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("../escaped.ttf"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        assertFalse(
            "Zip-Slip traversal entry must be rejected",
            CloudAssetsSyncManager.extractFontDirectoryZipSafely(evilZip, File(tempRoot, "extract_evil")),
        )

        // 4. Payload active UI font binding + switching back to system default (null) via LWW
        val syncedFontA = fontA.copy(cloudKey = upA.cloudKey)
        val styleWithCustomUiFont = ReadingStyle(appFontName = "MiSans", appFontPath = syncedFontA.path)
        val payloadWithFont = BookRepositoryPersistence.buildCloudSyncPayload(
            books = emptyList(),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = 5_000L,
            style = styleWithCustomUiFont,
            styleUpdatedAtMillis = 5_000L,
            styleFieldTimestamps = mapOf("appFontPath" to 5_000L, "appFontName" to 5_000L),
            fonts = listOf(syncedFontA),
        )
        assertEquals(upA.cloudKey, payloadWithFont.optString("activeAppFontCloudKey"))

        // Device C doesn't have MiSans installed yet -> flags pending hydration & active hot-apply
        val mergeOnC = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = payloadWithFont,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localStyle = ReadingStyle(),
            localStyleUpdatedAtMillis = 1_000L,
            localFonts = emptyList(),
        )
        assertTrue(mergeOnC.shouldApplyRemoteAppFont)
        assertEquals(upA.cloudKey, mergeOnC.pendingRemoteAppFontCloudKey)
        assertEquals(1, mergeOnC.remoteFontsToHydrate.size)

        // Device A switches back to System Default font (null) at t=9000 -> Device B (currently using MiSans at t=5000) MUST clear to null!
        val payloadSystemDefault = BookRepositoryPersistence.buildCloudSyncPayload(
            books = emptyList(),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = 9_000L,
            style = ReadingStyle(appFontName = null, appFontPath = null),
            styleUpdatedAtMillis = 9_000L,
            styleFieldTimestamps = mapOf("appFontPath" to 9_000L, "appFontName" to 9_000L),
            fonts = listOf(syncedFontA),
        )
        val mergeClearToSystem = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = payloadSystemDefault,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localStyle = ReadingStyle(appFontName = "MiSans", appFontPath = downloaded.path),
            localStyleUpdatedAtMillis = 5_000L,
            localStyleFieldTimestamps = mapOf("appFontPath" to 5_000L, "appFontName" to 5_000L),
            localFonts = listOf(downloaded),
        )
        assertTrue(mergeClearToSystem.styleChanged)
        assertEquals(null, mergeClearToSystem.style?.appFontPath)
        assertEquals(null, mergeClearToSystem.style?.appFontName)

        // 5. Font deletion tombstone propagates cross-device deletion & prevents resurrection
        val payloadDeletedFont = BookRepositoryPersistence.buildCloudSyncPayload(
            books = emptyList(),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = 12_000L,
            fonts = emptyList(),
            deletedFontTombstones = mapOf(upA.cloudKey to 12_000L),
        )
        val mergeDeleteFont = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = payloadDeletedFont,
            localBooks = emptyList(),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localFonts = listOf(downloaded),
        )
        assertTrue(mergeDeleteFont.fontsChanged)
        assertTrue(mergeDeleteFont.fonts!!.isEmpty())
        assertEquals(1, mergeDeleteFont.deletedLocalFonts.size)
    }

    @Test
    fun phase2C_cloudStorageUsageAndConservativeOrphanCleanup_protectsRefsManifestAndGraceWindow() {
        val nowMs = 1_800_000_000_000L
        val oldTs = nowMs - 20L * 60L * 1000L // 20 min ago (eligible for orphan cleanup)
        val freshTs = nowMs - 60L * 1000L // 1 min ago (inside 5-min grace window!)

        val activeBookKey = "books/${"a".repeat(64)}.epub"
        val remoteOnlyBookKey = "books/${"b".repeat(64)}.epub"
        val activeCoverKey = "covers/custom_${"c".repeat(64)}.jpg"
        val activeFontKey = "fonts/${"d".repeat(64)}.ttf"
        val recentUploadKey = "books/${"e".repeat(64)}.epub"
        val staleOrphanCoverKey = "covers/custom_${"f".repeat(64)}.jpg"
        val staleOrphanFontKey = "fonts/${"0".repeat(64)}.zip"

        val remoteManifest = org.json.JSONObject().apply {
            put(
                "books",
                org.json.JSONArray().put(
                    org.json.JSONObject().apply {
                        put("id", "other-device-book")
                        put("cloudBlobKey", remoteOnlyBookKey)
                    },
                ),
            )
            put("activeAppFontCloudKey", activeFontKey)
        }.toString().toByteArray(Charsets.UTF_8)

        val objects = linkedMapOf(
            BookRepository.SYNC_FILE_NAME to (remoteManifest to oldTs),
            activeBookKey to (ByteArray(1000) to oldTs),
            remoteOnlyBookKey to (ByteArray(2000) to oldTs),
            activeCoverKey to (ByteArray(300) to oldTs),
            activeFontKey to (ByteArray(400) to oldTs),
            recentUploadKey to (ByteArray(500) to freshTs),
            staleOrphanCoverKey to (ByteArray(600) to oldTs),
            staleOrphanFontKey to (ByteArray(700) to oldTs),
        )

        val backend = object : CloudSyncBackend {
            override val providerLabel: String = "FakeS3"
            override fun testConnection(): CloudConnectionTestResult = CloudConnectionTestResult(true, "ok")
            override fun headObject(relativePath: String): CloudObjectHead =
                objects[relativePath]?.let { CloudObjectHead(true, it.first.size.toLong()) } ?: CloudObjectHead(false)
            override fun getObject(relativePath: String): CloudObjectDownload? =
                objects[relativePath]?.let { CloudObjectDownload(it.first) }
            override fun putObject(relativePath: String, bytes: ByteArray, contentType: String, ifMatchEtag: String?): String {
                objects[relativePath] = bytes.copyOf() to nowMs
                return "\"etag\""
            }
            override fun putFile(relativePath: String, file: File, contentType: String, onProgress: ((Long, Long) -> Unit)?): String {
                objects[relativePath] = file.readBytes() to nowMs
                return "\"etag\""
            }
            override fun getFile(relativePath: String, destFile: File, onProgress: ((Long, Long) -> Unit)?): Boolean = false
            override fun deleteObject(relativePath: String): Boolean = objects.remove(relativePath) != null
            override fun listObjects(prefix: String): List<CloudObjectSummary> =
                objects.entries
                    .filter { it.key.startsWith(prefix) }
                    .map { (k, v) -> CloudObjectSummary(k, v.first.size.toLong(), v.second) }
        }

        val settings = CloudSyncSettings(
            enabled = true,
            provider = CloudSyncProvider.S3,
            s3Endpoint = "https://acct.r2.cloudflarestorage.com",
            s3Bucket = "b",
            s3AccessKeyId = "ak",
            s3SecretAccessKey = "sk",
        )
        val localBook = BookEntry(
            id = "local-1",
            title = "书1",
            author = "作者",
            format = BookFormat.epub,
            bookDir = "",
            sourcePath = "",
            importedAtMillis = 1_000L,
            chapters = emptyList(),
            cloudBlobKey = activeBookKey,
            cloudCoverKey = activeCoverKey,
        )

        val report = CloudAssetsSyncManager.inspectCloudStorageUsage(
            settings = settings,
            localBooks = listOf(localBook),
            localFonts = emptyList(),
            pendingLocalBooks = emptyList(),
            backend = backend,
            nowMillis = nowMs,
        )
        assertTrue(report.supportsListing)
        assertEquals(3, report.booksCount)
        assertEquals(3500L, report.booksBytes)
        assertEquals(2, report.coversCount)
        assertEquals(900L, report.coversBytes)
        assertEquals(2, report.fontsCount)
        assertEquals(1100L, report.fontsBytes)
        assertEquals(setOf(staleOrphanCoverKey, staleOrphanFontKey), report.orphanKeys.toSet())
        assertEquals(1300L, report.orphanBytes)
        assertFalse("Recent upload within 5-min grace window must NOT be marked orphan", recentUploadKey in report.orphanKeys)
        assertFalse("Remote-only manifest reference must NOT be marked orphan", remoteOnlyBookKey in report.orphanKeys)

        val (deleted, failed) = CloudAssetsSyncManager.deleteCloudOrphanObjects(
            orphanKeys = report.orphanKeys + BookRepository.SYNC_FILE_NAME, // Even if manifest is passed, must be ignored!
            backend = backend,
        )
        assertEquals(2, deleted)
        assertEquals(0, failed)
        assertTrue("Manifest must NEVER be deleted", objects.containsKey(BookRepository.SYNC_FILE_NAME))
        assertTrue(objects.containsKey(activeBookKey))
        assertTrue(objects.containsKey(remoteOnlyBookKey))
        assertTrue(objects.containsKey(recentUploadKey))
        assertFalse(objects.containsKey(staleOrphanCoverKey))
        assertFalse(objects.containsKey(staleOrphanFontKey))
    }

    @Test
    fun wave54_bookmarkDeletionTombstones_preventBidirectionalResurrectionAndPropagateCrossDevice() {
        val now = System.currentTimeMillis()
        val createdAt = now - 60_000L
        val deletedAt = now - 10_000L
        val bmKeep = com.squartor.reader.model.BookBookmark(
            id = "bm_keep_1",
            chapterIndex = 1,
            page = 2,
            pageCount = 10,
            progress = 0.25,
            createdAtMillis = createdAt,
            snippet = "保留的标注",
        )
        val bmDeleted = com.squartor.reader.model.BookBookmark(
            id = "bm_del_2",
            chapterIndex = 3,
            page = 4,
            pageCount = 10,
            progress = 0.45,
            createdAtMillis = createdAt + 1_000L,
            snippet = "被删掉的标注",
        )
        val remoteBook = BookEntry(
            id = "book-bm-1",
            title = "测试小说",
            author = "作者",
            format = BookFormat.epub,
            bookDir = "",
            sourcePath = "",
            importedAtMillis = createdAt - 10_000L,
            chapters = emptyList(),
            lastReadAtMillis = createdAt + 2_000L,
            metaUpdatedAtMillis = createdAt + 2_000L,
            bookmarks = listOf(bmKeep, bmDeleted),
        )
        val remotePayload = BookRepositoryPersistence.buildCloudSyncPayload(
            books = listOf(remoteBook),
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = createdAt + 5_000L,
        )

        // 1. Device A deletes `bmDeleted` locally and renames `bmKeep`, then runs bidirectional sync against stale cloud
        val localRenamedKeep = bmKeep.copy(customTitle = "主线伏笔")
        val localBookAfterDelete = remoteBook.copy(
            metaUpdatedAtMillis = deletedAt,
            bookmarks = listOf(localRenamedKeep),
        )
        val mergeOnDeviceA = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = remotePayload,
            localBooks = listOf(localBookAfterDelete),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localDeletedBookmarkTombstones = mapOf(bmDeleted.id to deletedAt),
        )
        val mergedBookA = mergeOnDeviceA.books.single()
        assertEquals(
            "Deleted bookmark must NOT resurrect when merging older cloud snapshot",
            listOf(bmKeep.id),
            mergedBookA.bookmarks.map { it.id },
        )
        assertEquals(
            "Local bookmark customTitle rename must NOT be overwritten by older remote snapshot",
            "主线伏笔",
            mergedBookA.bookmarks.single().customTitle,
        )
        assertEquals(deletedAt, mergeOnDeviceA.deletedBookmarkTombstones[bmDeleted.id])

        // 2. Device A uploads merged payload -> Device B (still holding both bookmarks) merges and removes `bmDeleted`
        val payloadFromA = BookRepositoryPersistence.buildCloudSyncPayload(
            books = mergeOnDeviceA.books,
            shelves = emptyList(),
            readingStats = emptyMap(),
            nowMillis = now,
            deletedBookmarkTombstones = mergeOnDeviceA.deletedBookmarkTombstones,
        )
        val tombObj = payloadFromA.optJSONObject("deletedBookmarks")
        assertTrue("Uploaded payload must carry deletedBookmarks tombstones", tombObj != null && tombObj.optLong(bmDeleted.id) == deletedAt)

        val mergeOnDeviceB = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = payloadFromA,
            localBooks = listOf(remoteBook),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
        )
        assertTrue("Device B must mark booksChanged when remote tombstone deletes a local bookmark", mergeOnDeviceB.booksChanged)
        val mergedBookB = mergeOnDeviceB.books.single()
        assertEquals(listOf(bmKeep.id), mergedBookB.bookmarks.map { it.id })
        assertEquals("主线伏笔", mergedBookB.bookmarks.single().customTitle)
        assertEquals(deletedAt, mergeOnDeviceB.deletedBookmarkTombstones[bmDeleted.id])

        // 3. Re-creating a bookmark with a newer timestamp clears the stale tombstone and survives merge
        val recreatedBm = bmDeleted.copy(createdAtMillis = now + 5_000L, snippet = "重新标注")
        val mergeAfterRecreate = BookRepositoryPersistence.mergeCloudSyncPayload(
            payload = payloadFromA,
            localBooks = listOf(localBookAfterDelete.copy(bookmarks = listOf(localRenamedKeep, recreatedBm))),
            localShelves = emptyList(),
            localReadingStats = emptyMap(),
            localDeletedBookmarkTombstones = mergeOnDeviceA.deletedBookmarkTombstones,
        )
        val mergedAfterRecreate = mergeAfterRecreate.books.single()
        assertEquals(setOf(bmKeep.id, bmDeleted.id), mergedAfterRecreate.bookmarks.map { it.id }.toSet())
        assertFalse(
            "Stale tombstone older than recreated bookmark must be cleared",
            mergeAfterRecreate.deletedBookmarkTombstones.containsKey(bmDeleted.id),
        )
    }
}
