package com.squartor.reader.data

import android.content.Context
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.ui.screens.hasUnseenUpdate
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.CloudSyncProvider
import com.squartor.reader.model.CloudSyncSettings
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
}
