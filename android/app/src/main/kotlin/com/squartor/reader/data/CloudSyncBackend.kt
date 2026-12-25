package com.squartor.reader.data

import com.squartor.reader.model.CloudSyncProvider
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.S3ProviderPreset
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.net.UnknownHostException
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLException
import javax.xml.parsers.DocumentBuilderFactory
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import org.w3c.dom.Element

data class CloudObjectDownload(
    val bytes: ByteArray,
    val etag: String? = null,
)

data class CloudObjectHead(
    val exists: Boolean,
    val contentLength: Long = -1L,
    val etag: String? = null,
)

data class CloudObjectSummary(
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long? = null,
)

data class CloudSyncDownloadResult(
    val payload: JSONObject,
    val etag: String? = null,
)

data class CloudConnectionTestResult(
    val ok: Boolean,
    val message: String,
    val latencyMs: Long = 0L,
)

internal class CloudSyncConflictException(message: String) : IllegalStateException(message)

internal interface CloudSyncBackend {
    val providerLabel: String
    fun testConnection(): CloudConnectionTestResult
    fun headObject(relativePath: String): CloudObjectHead
    fun getObject(relativePath: String): CloudObjectDownload?
    fun putObject(
        relativePath: String,
        bytes: ByteArray,
        contentType: String = "application/octet-stream",
        ifMatchEtag: String? = null,
    ): String?
    fun putFile(
        relativePath: String,
        file: File,
        contentType: String = "application/octet-stream",
        onProgress: ((bytesWritten: Long, totalBytes: Long) -> Unit)? = null,
    ): String?
    fun getFile(
        relativePath: String,
        destFile: File,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)? = null,
    ): Boolean
    fun deleteObject(relativePath: String): Boolean
    fun listObjects(prefix: String = ""): List<CloudObjectSummary> = emptyList()
}

internal fun normalizeStrongEtagForIfMatch(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    if (trimmed == "*") return "*"
    // RFC 7232 §3.1: If-Match always uses strong comparison; weak ETags (W/"...") fail with 412.
    if (trimmed.startsWith("W/", ignoreCase = true)) return null
    val unwrapped = if (trimmed.length >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
        trimmed.substring(1, trimmed.length - 1).trim()
    } else {
        trimmed
    }
    if (unwrapped.isEmpty()) return null
    return "\"$unwrapped\""
}

internal object CloudSyncBackendFactory {
    fun create(settings: CloudSyncSettings): CloudSyncBackend = when (settings.provider) {
        CloudSyncProvider.WEBDAV -> WebDavCloudSyncBackend(settings)
        CloudSyncProvider.S3 -> S3CompatibleCloudSyncBackend(settings)
    }

    fun testConnection(settings: CloudSyncSettings): CloudConnectionTestResult {
        if (!settings.configured) {
            return CloudConnectionTestResult(ok = false, message = settings.missingConfigHint)
        }
        val startNs = System.nanoTime()
        return try {
            val result = create(settings).testConnection()
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            result.copy(latencyMs = if (result.latencyMs > 0L) result.latencyMs else elapsedMs)
        } catch (t: Throwable) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            CloudConnectionTestResult(
                ok = false,
                message = t.message?.takeIf { it.isNotBlank() } ?: "连接测试失败",
                latencyMs = elapsedMs,
            )
        }
    }
}

internal class WebDavCloudSyncBackend(
    private val settings: CloudSyncSettings,
) : CloudSyncBackend {
    override val providerLabel: String = "WebDAV"

    override fun testConnection(): CloudConnectionTestResult {
        val startNs = System.nanoTime()
        val folderUrl = with(BookRepositoryPersistence) { resolveWebDavFolderUrl(settings) }
        val fileUrl = URL(folderUrl, BookRepository.SYNC_FILE_NAME)
        var conn: HttpURLConnection? = null
        try {
            conn = (fileUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 15_000
                requestMethod = "HEAD"
                setRequestProperty("Authorization", with(BookRepositoryPersistence) { basicAuthHeader(settings) })
            }
            val code = conn.responseCode
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            return when {
                code in 200..299 -> CloudConnectionTestResult(
                    ok = true,
                    message = "WebDAV 连接正常，已发现云端备份（${latencyMs} ms）",
                    latencyMs = latencyMs,
                )
                code == HttpURLConnection.HTTP_NOT_FOUND -> CloudConnectionTestResult(
                    ok = true,
                    message = "WebDAV 连接正常，远端尚未上传备份（${latencyMs} ms）",
                    latencyMs = latencyMs,
                )
                code == HttpURLConnection.HTTP_BAD_METHOD || code == 405 -> {
                    // Some WebDAV servers disallow HEAD; fall back to lightweight GET probe.
                    conn.disconnect()
                    conn = null
                    val existing = getObject(BookRepository.SYNC_FILE_NAME)
                    val totalMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    CloudConnectionTestResult(
                        ok = true,
                        message = if (existing != null) {
                            "WebDAV 连接正常，已发现云端备份（${totalMs} ms）"
                        } else {
                            "WebDAV 连接正常，远端尚未上传备份（${totalMs} ms）"
                        },
                        latencyMs = totalMs,
                    )
                }
                else -> throw with(BookRepositoryPersistence) { buildHttpSyncException(conn, code, "连接测试失败") }
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = false))
        } finally {
            conn?.disconnect()
        }
    }

    override fun headObject(relativePath: String): CloudObjectHead {
        val targetUrl = resolveRelativeUrl(relativePath)
        var conn: HttpURLConnection? = null
        try {
            conn = (targetUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 15_000
                requestMethod = "HEAD"
                setRequestProperty("Authorization", with(BookRepositoryPersistence) { basicAuthHeader(settings) })
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return CloudObjectHead(exists = false)
            }
            if (code !in 200..299) {
                throw with(BookRepositoryPersistence) { buildHttpSyncException(conn, code, "查询云端文件失败") }
            }
            return CloudObjectHead(
                exists = true,
                contentLength = conn.contentLengthLong,
                etag = conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotEmpty() },
            )
        } finally {
            conn?.disconnect()
        }
    }

    override fun getObject(relativePath: String): CloudObjectDownload? {
        val targetUrl = resolveRelativeUrl(relativePath)
        var conn: HttpURLConnection? = null
        try {
            conn = (targetUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 25_000
                requestMethod = "GET"
                setRequestProperty("Authorization", with(BookRepositoryPersistence) { basicAuthHeader(settings) })
                setRequestProperty("Accept", "application/json, application/octet-stream")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return null
            }
            if (code !in 200..299) {
                throw with(BookRepositoryPersistence) { buildHttpSyncException(conn, code, "下载失败") }
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            val etag = conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotEmpty() }
            return CloudObjectDownload(bytes = bytes, etag = etag)
        } finally {
            conn?.disconnect()
        }
    }

    override fun putObject(
        relativePath: String,
        bytes: ByteArray,
        contentType: String,
        ifMatchEtag: String?,
    ): String? {
        val folderUrl = with(BookRepositoryPersistence) { resolveWebDavFolderUrl(settings) }
        with(BookRepositoryPersistence) { ensureRemoteWebDavFolder(folderUrl, settings) }
        val cleanPath = relativePath.trim().trimStart('/')
        val segments = cleanPath.split('/').filter { it.isNotEmpty() }
        if (segments.size > 1) {
            var cur = folderUrl
            for (i in 0 until segments.lastIndex) {
                cur = URL(cur, "${segments[i]}/")
                with(BookRepositoryPersistence) { ensureRemoteWebDavFolder(cur, settings) }
            }
        }
        val targetUrl = URL(folderUrl, cleanPath)
        val normalizedIfMatch = normalizeStrongEtagForIfMatch(ifMatchEtag)
        val conn = (targetUrl.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 25_000
            requestMethod = "PUT"
            doOutput = true
            setRequestProperty("Authorization", with(BookRepositoryPersistence) { basicAuthHeader(settings) })
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", contentType)
            if (normalizedIfMatch != null) {
                setRequestProperty("If-Match", normalizedIfMatch)
            }
            setFixedLengthStreamingMode(bytes.size)
        }
        try {
            conn.outputStream.use { out ->
                out.write(bytes)
                out.flush()
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_PRECON_FAILED) {
                throw CloudSyncConflictException("云端同步文件已被其他设备更新，请重新合并")
            }
            if (code !in 200..299) {
                throw with(BookRepositoryPersistence) { buildHttpSyncException(conn, code, "上传失败") }
            }
            return conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotEmpty() }
        } finally {
            conn.disconnect()
        }
    }

    override fun putFile(
        relativePath: String,
        file: File,
        contentType: String,
        onProgress: ((bytesWritten: Long, totalBytes: Long) -> Unit)?,
    ): String? {
        if (!file.exists() || !file.isFile) {
            throw IllegalStateException("待上传的本地文件不存在")
        }
        val totalBytes = file.length().coerceAtLeast(0L)
        val folderUrl = with(BookRepositoryPersistence) { resolveWebDavFolderUrl(settings) }
        with(BookRepositoryPersistence) { ensureRemoteWebDavFolder(folderUrl, settings) }
        val cleanPath = relativePath.trim().trimStart('/')
        val segments = cleanPath.split('/').filter { it.isNotEmpty() }
        if (segments.size > 1) {
            var cur = folderUrl
            for (i in 0 until segments.lastIndex) {
                cur = URL(cur, "${segments[i]}/")
                with(BookRepositoryPersistence) { ensureRemoteWebDavFolder(cur, settings) }
            }
        }
        val targetUrl = URL(folderUrl, cleanPath)
        val conn = (targetUrl.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 120_000
            requestMethod = "PUT"
            doOutput = true
            setRequestProperty("Authorization", with(BookRepositoryPersistence) { basicAuthHeader(settings) })
            setRequestProperty("Content-Type", contentType)
            setFixedLengthStreamingMode(totalBytes)
        }
        try {
            conn.outputStream.use { out ->
                FileInputStream(file).use { input ->
                    val buf = ByteArray(64 * 1024)
                    var written = 0L
                    var lastReportMs = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        written += read
                        if (onProgress != null) {
                            val now = System.currentTimeMillis()
                            if (written >= totalBytes || now - lastReportMs >= 60L) {
                                lastReportMs = now
                                onProgress(written, totalBytes)
                            }
                        }
                    }
                    out.flush()
                }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw with(BookRepositoryPersistence) { buildHttpSyncException(conn, code, "上传书籍文件失败") }
            }
            onProgress?.invoke(totalBytes, totalBytes)
            return conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotEmpty() }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = false))
        } finally {
            conn.disconnect()
        }
    }

    override fun getFile(
        relativePath: String,
        destFile: File,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)?,
    ): Boolean {
        val targetUrl = resolveRelativeUrl(relativePath)
        var conn: HttpURLConnection? = null
        val parent = destFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        try {
            conn = (targetUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 120_000
                requestMethod = "GET"
                setRequestProperty("Authorization", with(BookRepositoryPersistence) { basicAuthHeader(settings) })
                setRequestProperty("Accept-Encoding", "identity")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return false
            }
            if (code !in 200..299) {
                throw with(BookRepositoryPersistence) { buildHttpSyncException(conn, code, "下载书籍文件失败") }
            }
            val totalBytes = conn.contentLengthLong
            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var readTotal = 0L
                    var lastReportMs = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        readTotal += read
                        if (onProgress != null) {
                            val now = System.currentTimeMillis()
                            if ((totalBytes > 0L && readTotal >= totalBytes) || now - lastReportMs >= 60L) {
                                lastReportMs = now
                                onProgress(readTotal, totalBytes)
                            }
                        }
                    }
                    out.flush()
                }
            }
            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            onProgress?.invoke(destFile.length(), if (totalBytes > 0L) totalBytes else destFile.length())
            return true
        } catch (e: IllegalStateException) {
            runCatching { partFile.delete() }
            throw e
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = false))
        } finally {
            conn?.disconnect()
        }
    }

    override fun deleteObject(relativePath: String): Boolean {
        val targetUrl = resolveRelativeUrl(relativePath)
        var conn: HttpURLConnection? = null
        try {
            conn = (targetUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 20_000
                requestMethod = "DELETE"
                setRequestProperty("Authorization", with(BookRepositoryPersistence) { basicAuthHeader(settings) })
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return false
            if (code !in 200..299) {
                throw with(BookRepositoryPersistence) { buildHttpSyncException(conn, code, "删除云端文件失败") }
            }
            return true
        } finally {
            conn?.disconnect()
        }
    }

    override fun listObjects(prefix: String): List<CloudObjectSummary> {
        val folderUrl = with(BookRepositoryPersistence) { resolveWebDavFolderUrl(settings) }
        val cleanPrefix = prefix.trim().trim('/')
        val targetUrl = if (cleanPrefix.isEmpty()) folderUrl else URL(folderUrl, "$cleanPrefix/")
        val propfindXml =
            """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:getcontentlength/><d:getlastmodified/><d:resourcetype/></d:prop></d:propfind>"""
        val mediaType = "application/xml; charset=utf-8".toMediaTypeOrNull()
        val req = Request.Builder()
            .url(targetUrl.toString())
            .header("Authorization", with(BookRepositoryPersistence) { basicAuthHeader(settings) })
            .header("Depth", "1")
            .method("PROPFIND", propfindXml.toRequestBody(mediaType))
            .build()
        try {
            sharedWebDavHttpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return emptyList()
                if (resp.code == 405 || resp.code == 501) {
                    throw UnsupportedOperationException("当前 WebDAV 服务器不支持目录列举")
                }
                if (resp.code !in 200..299) {
                    throw IllegalStateException("列举云端文件失败（HTTP ${resp.code}）")
                }
                val xml = resp.body?.string().orEmpty()
                return parseWebDavPropfindXml(xml, baseFolderPath = folderUrl.path)
            }
        } catch (u: UnsupportedOperationException) {
            throw u
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = false))
        }
    }

    private fun resolveRelativeUrl(relativePath: String): URL {
        val folderUrl = with(BookRepositoryPersistence) { resolveWebDavFolderUrl(settings) }
        return URL(folderUrl, relativePath.trim().trimStart('/'))
    }

    companion object {
        private val sharedWebDavHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        internal fun parseWebDavPropfindXml(
            xml: String,
            baseFolderPath: String,
        ): List<CloudObjectSummary> {
            val trimmed = xml.trim()
            if (trimmed.isEmpty()) return emptyList()
            val normalizedBase = "/" + baseFolderPath.trim('/').let { if (it.isEmpty()) "" else "$it/" }
            val doc = runCatching { parseXmlDocumentSafely(trimmed) }.getOrNull() ?: return emptyList()
            val responseNodes = doc.getElementsByTagNameNS("*", "response")
            val out = ArrayList<CloudObjectSummary>()
            for (i in 0 until responseNodes.length) {
                val elem = responseNodes.item(i) as? Element ?: continue
                val resTypes = elem.getElementsByTagNameNS("*", "collection")
                if (resTypes.length > 0) continue
                val rawHref = firstElementText(elem, "href")?.trim().orEmpty()
                if (rawHref.isEmpty()) continue
                val hrefPath = runCatching {
                    val parsedPath = if (rawHref.startsWith("http://", ignoreCase = true) ||
                        rawHref.startsWith("https://", ignoreCase = true)
                    ) {
                        URI(rawHref).rawPath.orEmpty()
                    } else {
                        rawHref.substringBefore('?').substringBefore('#')
                    }
                    URLDecoder.decode(parsedPath.replace("+", "%2B"), "UTF-8")
                }.getOrDefault(rawHref)
                val normalizedHref = if (hrefPath.startsWith("/")) hrefPath else "/$hrefPath"
                if (normalizedHref.endsWith("/")) continue
                val rel = when {
                    normalizedBase == "/" -> normalizedHref.trimStart('/')
                    normalizedHref.startsWith(normalizedBase, ignoreCase = false) ->
                        normalizedHref.removePrefix(normalizedBase)
                    normalizedHref.startsWith(normalizedBase, ignoreCase = true) ->
                        normalizedHref.substring(normalizedBase.length)
                    else -> continue
                }.trimStart('/')
                if (rel.isEmpty() || rel.endsWith("/")) continue
                val sizeBytes = firstElementText(elem, "getcontentlength")?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val lastModStr = firstElementText(elem, "getlastmodified")?.trim().orEmpty()
                val lastModMillis = parseCloudTimestampMillis(lastModStr)
                out.add(
                    CloudObjectSummary(
                        relativePath = rel,
                        sizeBytes = sizeBytes,
                        lastModifiedMillis = lastModMillis,
                    ),
                )
            }
            return out
        }
    }
}

internal data class S3ResolvedTarget(
    val url: String,
    val hostHeader: String,
    val canonicalUri: String,
    val canonicalQueryString: String,
)

internal class S3CompatibleCloudSyncBackend(
    private val settings: CloudSyncSettings,
    private val client: OkHttpClient = sharedS3HttpClient,
    private val transferClient: OkHttpClient = sharedS3TransferHttpClient,
) : CloudSyncBackend {
    override val providerLabel: String = settings.s3Preset.label

    override fun testConnection(): CloudConnectionTestResult {
        val startNs = System.nanoTime()
        val syncTarget = resolveS3Target(settings, BookRepository.SYNC_FILE_NAME)
        val isR2 = isCloudflareR2Endpoint(settings)
        try {
            executeSigned(method = "HEAD", target = syncTarget, body = ByteArray(0)).use { resp ->
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                when {
                    resp.code in 200..299 -> return CloudConnectionTestResult(
                        ok = true,
                        message = "${settings.s3Preset.label} 连接正常，已发现云端备份（${latencyMs} ms）",
                        latencyMs = latencyMs,
                    )
                    resp.code == 404 -> return CloudConnectionTestResult(
                        ok = true,
                        message = "${settings.s3Preset.label} 连接正常，存储桶可访问（尚未上传备份，${latencyMs} ms）",
                        latencyMs = latencyMs,
                    )
                    resp.code == 403 -> {
                        // A 403 on HEAD of a non-existent key can happen when credentials lack ListBucket
                        // OR when credentials/signature are invalid. Probe bucket listing to disambiguate.
                        val listTarget = resolveS3BucketProbeTarget(settings)
                        executeSigned(method = "GET", target = listTarget, body = ByteArray(0)).use { listResp ->
                            val totalMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                            if (listResp.code in 200..299) {
                                return CloudConnectionTestResult(
                                    ok = true,
                                    message = "${settings.s3Preset.label} 连接正常，存储桶可访问（${totalMs} ms）",
                                    latencyMs = totalMs,
                                )
                            }
                            val body = runCatching { listResp.body?.string().orEmpty() }.getOrDefault("")
                            throw buildS3HttpException(listResp.code, body, "连接测试失败")
                        }
                    }
                    else -> {
                        val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        throw buildS3HttpException(resp.code, body, "连接测试失败")
                    }
                }
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = isR2))
        }
    }

    override fun headObject(relativePath: String): CloudObjectHead {
        val target = resolveS3Target(settings, relativePath)
        val isR2 = isCloudflareR2Endpoint(settings)
        try {
            executeSigned(method = "HEAD", target = target, body = ByteArray(0)).use { resp ->
                if (resp.code == 404) return CloudObjectHead(exists = false)
                if (resp.code !in 200..299) {
                    val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    throw buildS3HttpException(resp.code, body, "查询云端文件失败")
                }
                val contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val etag = resp.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
                return CloudObjectHead(exists = true, contentLength = contentLength, etag = etag)
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = isR2))
        }
    }

    override fun getObject(relativePath: String): CloudObjectDownload? {
        val target = resolveS3Target(settings, relativePath)
        val isR2 = isCloudflareR2Endpoint(settings)
        try {
            executeSigned(method = "GET", target = target, body = ByteArray(0)).use { resp ->
                if (resp.code == 404) return null
                if (resp.code !in 200..299) {
                    val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    throw buildS3HttpException(resp.code, body, "下载失败")
                }
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                val etag = resp.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
                return CloudObjectDownload(bytes = bytes, etag = etag)
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = isR2))
        }
    }

    override fun putObject(
        relativePath: String,
        bytes: ByteArray,
        contentType: String,
        ifMatchEtag: String?,
    ): String? {
        val target = resolveS3Target(settings, relativePath)
        val isR2 = isCloudflareR2Endpoint(settings)
        val extraHeaders = LinkedHashMap<String, String>()
        extraHeaders["content-type"] = contentType
        val normalizedIfMatch = normalizeStrongEtagForIfMatch(ifMatchEtag)
        if (normalizedIfMatch != null) {
            extraHeaders["if-match"] = normalizedIfMatch
        }
        try {
            executeSigned(
                method = "PUT",
                target = target,
                body = bytes,
                extraHeaders = extraHeaders,
                contentType = contentType,
            ).use { resp ->
                if (resp.code == 412) {
                    throw CloudSyncConflictException("云端同步文件已被其他设备更新，请重新合并")
                }
                if (resp.code !in 200..299) {
                    val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    throw buildS3HttpException(resp.code, body, "上传失败")
                }
                return resp.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = isR2))
        }
    }

    override fun putFile(
        relativePath: String,
        file: File,
        contentType: String,
        onProgress: ((bytesWritten: Long, totalBytes: Long) -> Unit)?,
    ): String? {
        if (!file.exists() || !file.isFile) {
            throw IllegalStateException("待上传的本地文件不存在")
        }
        val target = resolveS3Target(settings, relativePath)
        val isR2 = isCloudflareR2Endpoint(settings)
        val totalBytes = file.length().coerceAtLeast(0L)
        val region = settings.s3Region.trim().ifBlank { settings.s3Preset.defaultRegion }
        val resolvedMediaType = contentType.toMediaTypeOrNull()
        val payloadHash = sha256HexFile(file)
        val extraHeaders = LinkedHashMap<String, String>()
        extraHeaders["content-type"] = resolvedMediaType?.toString() ?: contentType
        val signedHeaders = buildS3SigV4HeadersWithHash(
            method = "PUT",
            hostHeader = target.hostHeader,
            canonicalUri = target.canonicalUri,
            canonicalQueryString = target.canonicalQueryString,
            payloadHash = payloadHash,
            accessKeyId = settings.s3AccessKeyId.trim(),
            secretAccessKey = settings.s3SecretAccessKey,
            region = region,
            extraHeaders = extraHeaders,
        )
        val streamingBody = object : RequestBody() {
            override fun contentType(): MediaType? = resolvedMediaType
            override fun contentLength(): Long = totalBytes
            override fun writeTo(sink: BufferedSink) {
                FileInputStream(file).use { input ->
                    val buf = ByteArray(64 * 1024)
                    var written = 0L
                    var lastReportMs = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        sink.write(buf, 0, read)
                        written += read
                        if (onProgress != null) {
                            val now = System.currentTimeMillis()
                            if (written >= totalBytes || now - lastReportMs >= 60L) {
                                lastReportMs = now
                                onProgress(written, totalBytes)
                            }
                        }
                    }
                }
            }
        }
        val reqBuilder = Request.Builder().url(target.url)
        for ((k, v) in signedHeaders) {
            if (!k.equals("host", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }
        reqBuilder.put(streamingBody)
        try {
            transferClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code !in 200..299) {
                    val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    throw buildS3HttpException(resp.code, body, "上传书籍文件失败")
                }
                onProgress?.invoke(totalBytes, totalBytes)
                return resp.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = isR2))
        }
    }

    override fun getFile(
        relativePath: String,
        destFile: File,
        onProgress: ((bytesRead: Long, totalBytes: Long) -> Unit)?,
    ): Boolean {
        val target = resolveS3Target(settings, relativePath)
        val isR2 = isCloudflareR2Endpoint(settings)
        val parent = destFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        try {
            executeSigned(
                method = "GET",
                target = target,
                body = ByteArray(0),
                httpClient = transferClient,
            ).use { resp ->
                if (resp.code == 404) return false
                if (resp.code !in 200..299) {
                    val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    throw buildS3HttpException(resp.code, body, "下载书籍文件失败")
                }
                val respBody = resp.body ?: throw IllegalStateException("云端文件响应为空")
                val totalBytes = respBody.contentLength()
                respBody.byteStream().use { input ->
                    FileOutputStream(partFile).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var readTotal = 0L
                        var lastReportMs = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            readTotal += read
                            if (onProgress != null) {
                                val now = System.currentTimeMillis()
                                if ((totalBytes > 0L && readTotal >= totalBytes) || now - lastReportMs >= 60L) {
                                    lastReportMs = now
                                    onProgress(readTotal, totalBytes)
                                }
                            }
                        }
                        out.flush()
                    }
                }
                if (destFile.exists()) destFile.delete()
                if (!partFile.renameTo(destFile)) {
                    partFile.copyTo(destFile, overwrite = true)
                    partFile.delete()
                }
                onProgress?.invoke(destFile.length(), if (totalBytes > 0L) totalBytes else destFile.length())
                return true
            }
        } catch (e: IllegalStateException) {
            runCatching { partFile.delete() }
            throw e
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = isR2))
        }
    }

    override fun deleteObject(relativePath: String): Boolean {
        val target = resolveS3Target(settings, relativePath)
        val isR2 = isCloudflareR2Endpoint(settings)
        try {
            executeSigned(method = "DELETE", target = target, body = ByteArray(0)).use { resp ->
                if (resp.code == 404) return false
                if (resp.code !in 200..299) {
                    val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                    throw buildS3HttpException(resp.code, body, "删除云端文件失败")
                }
                return true
            }
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = isR2))
        }
    }

    override fun listObjects(prefix: String): List<CloudObjectSummary> {
        val isR2 = isCloudflareR2Endpoint(settings)
        val bucketPrefix = settings.s3PathPrefix.trim().trim('/')
        val results = ArrayList<CloudObjectSummary>()
        var continuationToken: String? = null
        try {
            for (page in 0 until 25) {
                val target = resolveS3ListTarget(
                    settings = settings,
                    prefix = prefix,
                    continuationToken = continuationToken,
                    maxKeys = 1000,
                )
                executeSigned(method = "GET", target = target, body = ByteArray(0)).use { resp ->
                    if (resp.code == 404) return results
                    if (resp.code !in 200..299) {
                        val body = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        throw buildS3HttpException(resp.code, body, "列举云端文件失败")
                    }
                    val xml = resp.body?.string().orEmpty()
                    val parsed = parseS3ListObjectsV2Xml(xml, stripPrefix = bucketPrefix)
                    results.addAll(parsed.objects)
                    if (!parsed.isTruncated || parsed.nextContinuationToken.isNullOrBlank()) {
                        return results
                    }
                    continuationToken = parsed.nextContinuationToken
                }
            }
            return results
        } catch (e: IllegalStateException) {
            throw e
        } catch (t: Throwable) {
            throw IllegalStateException(formatNetworkError(t, isCloudflareR2 = isR2))
        }
    }

    private fun executeSigned(
        method: String,
        target: S3ResolvedTarget,
        body: ByteArray,
        extraHeaders: Map<String, String> = emptyMap(),
        contentType: String? = null,
        httpClient: OkHttpClient = client,
    ): okhttp3.Response {
        val region = settings.s3Region.trim().ifBlank { settings.s3Preset.defaultRegion }
        val resolvedMediaType = contentType?.toMediaTypeOrNull()
        val effectiveExtraHeaders = if (resolvedMediaType != null) {
            LinkedHashMap(extraHeaders).apply {
                put("content-type", resolvedMediaType.toString())
            }
        } else {
            extraHeaders
        }
        val signedHeaders = buildS3SigV4Headers(
            method = method,
            hostHeader = target.hostHeader,
            canonicalUri = target.canonicalUri,
            canonicalQueryString = target.canonicalQueryString,
            payloadBytes = body,
            accessKeyId = settings.s3AccessKeyId.trim(),
            secretAccessKey = settings.s3SecretAccessKey,
            region = region,
            extraHeaders = effectiveExtraHeaders,
        )
        val reqBuilder = Request.Builder().url(target.url)
        for ((k, v) in signedHeaders) {
            if (!k.equals("host", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }
        // Prevent OkHttp's BridgeInterceptor from injecting `Accept-Encoding: gzip` on S3 GET,
        // which can cause Cloudflare / CDN proxies to compress JSON and downgrade strong ETags
        // into weak `W/"..."` ETags that subsequently trigger HTTP 412 on conditional `If-Match` PUT.
        if (method == "GET") {
            reqBuilder.header("Accept-Encoding", "identity")
        }
        when (method) {
            "PUT" -> reqBuilder.put(body.toRequestBody(resolvedMediaType))
            "HEAD" -> reqBuilder.head()
            "DELETE" -> reqBuilder.delete()
            else -> reqBuilder.get()
        }
        return httpClient.newCall(reqBuilder.build()).execute()
    }

    companion object {
        private val AMZ_DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.US).withZone(ZoneOffset.UTC)
        private val DATE_STAMP_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US).withZone(ZoneOffset.UTC)

        private val sharedS3HttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        private val sharedS3TransferHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.MINUTES)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        internal fun resolveS3Target(
            settings: CloudSyncSettings,
            relativePath: String,
        ): S3ResolvedTarget {
            if (!settings.s3Configured) {
                throw IllegalStateException(settings.missingConfigHint)
            }
            val parsed = parseS3Endpoint(settings.s3Endpoint)
            val bucket = settings.s3Bucket.trim().trim('/')
            if (bucket.isEmpty()) {
                throw IllegalStateException("请填写 S3 存储桶名称")
            }
            val prefix = settings.s3PathPrefix.trim().trim('/')
            val rel = relativePath.trim().trimStart('/')
            val objectKey = when {
                prefix.isEmpty() -> rel
                rel.isEmpty() -> prefix
                else -> "$prefix/$rel"
            }
            return buildTargetFromEndpoint(
                endpointUri = parsed,
                bucket = bucket,
                objectKey = objectKey,
                forcePathStyle = settings.s3ForcePathStyle,
                queryParams = emptyMap(),
            )
        }

        internal fun resolveS3BucketProbeTarget(settings: CloudSyncSettings): S3ResolvedTarget {
            if (!settings.s3Configured) {
                throw IllegalStateException(settings.missingConfigHint)
            }
            val parsed = parseS3Endpoint(settings.s3Endpoint)
            val bucket = settings.s3Bucket.trim().trim('/')
            return buildTargetFromEndpoint(
                endpointUri = parsed,
                bucket = bucket,
                objectKey = "",
                forcePathStyle = settings.s3ForcePathStyle,
                queryParams = mapOf("list-type" to "2", "max-keys" to "1"),
            )
        }

        internal data class S3ListObjectsPage(
            val objects: List<CloudObjectSummary>,
            val isTruncated: Boolean,
            val nextContinuationToken: String?,
        )

        internal fun resolveS3ListTarget(
            settings: CloudSyncSettings,
            prefix: String = "",
            continuationToken: String? = null,
            maxKeys: Int = 1000,
        ): S3ResolvedTarget {
            if (!settings.s3Configured) {
                throw IllegalStateException(settings.missingConfigHint)
            }
            val parsed = parseS3Endpoint(settings.s3Endpoint)
            val bucket = settings.s3Bucket.trim().trim('/')
            if (bucket.isEmpty()) {
                throw IllegalStateException("请填写 S3 存储桶名称")
            }
            val bucketPrefix = settings.s3PathPrefix.trim().trim('/')
            val subPrefix = prefix.trim().trimStart('/')
            val effectivePrefix = when {
                bucketPrefix.isEmpty() -> subPrefix
                subPrefix.isEmpty() -> "$bucketPrefix/"
                else -> "$bucketPrefix/$subPrefix"
            }
            val params = LinkedHashMap<String, String>(4)
            params["list-type"] = "2"
            params["max-keys"] = maxKeys.coerceIn(1, 1000).toString()
            if (effectivePrefix.isNotEmpty()) {
                params["prefix"] = effectivePrefix
            }
            if (!continuationToken.isNullOrBlank()) {
                params["continuation-token"] = continuationToken
            }
            return buildTargetFromEndpoint(
                endpointUri = parsed,
                bucket = bucket,
                objectKey = "",
                forcePathStyle = settings.s3ForcePathStyle,
                queryParams = params,
            )
        }

        internal fun parseS3ListObjectsV2Xml(
            xml: String,
            stripPrefix: String = "",
        ): S3ListObjectsPage {
            val trimmed = xml.trim()
            if (trimmed.isEmpty()) {
                return S3ListObjectsPage(objects = emptyList(), isTruncated = false, nextContinuationToken = null)
            }
            val doc = runCatching { parseXmlDocumentSafely(trimmed) }.getOrNull()
                ?: return S3ListObjectsPage(objects = emptyList(), isTruncated = false, nextContinuationToken = null)
            val root = doc.documentElement
            val isTruncated = firstElementText(root, "IsTruncated")
                ?.trim()
                ?.equals("true", ignoreCase = true) == true
            val nextToken = firstElementText(root, "NextContinuationToken")?.trim()?.takeIf { it.isNotEmpty() }
            val cleanStrip = stripPrefix.trim().trim('/')
            val expectedPrefix = if (cleanStrip.isEmpty()) "" else "$cleanStrip/"

            val contentsNodes = root.getElementsByTagNameNS("*", "Contents")
            val out = ArrayList<CloudObjectSummary>(contentsNodes.length)
            for (i in 0 until contentsNodes.length) {
                val elem = contentsNodes.item(i) as? Element ?: continue
                val rawKey = firstElementText(elem, "Key")?.trim().orEmpty()
                if (rawKey.isEmpty() || rawKey.endsWith("/")) continue
                val relKey = if (expectedPrefix.isEmpty()) {
                    rawKey.trimStart('/')
                } else if (rawKey.startsWith(expectedPrefix)) {
                    rawKey.removePrefix(expectedPrefix)
                } else {
                    continue
                }
                if (relKey.isEmpty() || relKey.endsWith("/")) continue
                val sizeBytes = firstElementText(elem, "Size")?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val lastModMillis = parseCloudTimestampMillis(firstElementText(elem, "LastModified")?.trim().orEmpty())
                out.add(
                    CloudObjectSummary(
                        relativePath = relKey,
                        sizeBytes = sizeBytes,
                        lastModifiedMillis = lastModMillis,
                    ),
                )
            }
            return S3ListObjectsPage(
                objects = out,
                isTruncated = isTruncated,
                nextContinuationToken = nextToken,
            )
        }

        private fun parseS3Endpoint(rawEndpoint: String): URI {
            val trimmed = rawEndpoint.trim().trimEnd('/')
            val uri = try {
                URI(trimmed)
            } catch (_: Throwable) {
                throw IllegalStateException("S3 Endpoint 地址格式不正确")
            }
            val scheme = uri.scheme?.lowercase(Locale.US) ?: ""
            if (scheme != "http" && scheme != "https") {
                throw IllegalStateException("S3 Endpoint 需要以 http:// 或 https:// 开头")
            }
            if (uri.host.isNullOrBlank()) {
                throw IllegalStateException("S3 Endpoint 缺少服务器主机名")
            }
            return uri
        }

        private fun buildTargetFromEndpoint(
            endpointUri: URI,
            bucket: String,
            objectKey: String,
            forcePathStyle: Boolean,
            queryParams: Map<String, String>,
        ): S3ResolvedTarget {
            val scheme = endpointUri.scheme.lowercase(Locale.US)
            val rawHost = endpointUri.host
            val port = endpointUri.port
            val isDefaultPort = port == -1 || (scheme == "https" && port == 443) || (scheme == "http" && port == 80)
            val endpointBasePath = (endpointUri.rawPath ?: "").trim('/')

            val effectiveHost: String
            val rawPathSegments = ArrayList<String>(4)
            if (endpointBasePath.isNotEmpty()) {
                rawPathSegments.addAll(endpointBasePath.split('/').filter { it.isNotEmpty() })
            }
            if (forcePathStyle) {
                effectiveHost = rawHost
                rawPathSegments.add(bucket)
            } else {
                effectiveHost = if (rawHost.startsWith("$bucket.", ignoreCase = true)) {
                    rawHost
                } else {
                    "$bucket.$rawHost"
                }
            }
            if (objectKey.isNotEmpty()) {
                rawPathSegments.addAll(objectKey.split('/').filter { it.isNotEmpty() })
            }
            val canonicalUri = if (rawPathSegments.isEmpty()) {
                "/"
            } else {
                "/" + rawPathSegments.joinToString("/") { encodeRfc3986(it, encodeSlash = true) }
            }
            val canonicalQueryString = if (queryParams.isEmpty()) {
                ""
            } else {
                queryParams.entries
                    .map { (k, v) -> encodeRfc3986(k, encodeSlash = true) to encodeRfc3986(v, encodeSlash = true) }
                    .sortedWith(compareBy<Pair<String, String>> { it.first }.thenBy { it.second })
                    .joinToString("&") { (ek, ev) -> "$ek=$ev" }
            }
            val hostHeader = if (isDefaultPort) effectiveHost else "$effectiveHost:$port"
            val url = buildString {
                append(scheme).append("://").append(hostHeader).append(canonicalUri)
                if (canonicalQueryString.isNotEmpty()) {
                    append('?').append(canonicalQueryString)
                }
            }
            return S3ResolvedTarget(
                url = url,
                hostHeader = hostHeader,
                canonicalUri = canonicalUri,
                canonicalQueryString = canonicalQueryString,
            )
        }

        internal fun buildS3SigV4Headers(
            method: String,
            hostHeader: String,
            canonicalUri: String,
            canonicalQueryString: String,
            payloadBytes: ByteArray,
            accessKeyId: String,
            secretAccessKey: String,
            region: String,
            service: String = "s3",
            extraHeaders: Map<String, String> = emptyMap(),
            instant: Instant = Instant.now(),
        ): Map<String, String> = buildS3SigV4HeadersWithHash(
            method = method,
            hostHeader = hostHeader,
            canonicalUri = canonicalUri,
            canonicalQueryString = canonicalQueryString,
            payloadHash = sha256Hex(payloadBytes),
            accessKeyId = accessKeyId,
            secretAccessKey = secretAccessKey,
            region = region,
            service = service,
            extraHeaders = extraHeaders,
            instant = instant,
        )

        internal fun buildS3SigV4HeadersWithHash(
            method: String,
            hostHeader: String,
            canonicalUri: String,
            canonicalQueryString: String,
            payloadHash: String,
            accessKeyId: String,
            secretAccessKey: String,
            region: String,
            service: String = "s3",
            extraHeaders: Map<String, String> = emptyMap(),
            instant: Instant = Instant.now(),
        ): Map<String, String> {
            val amzDate = AMZ_DATE_FORMATTER.format(instant)
            val dateStamp = DATE_STAMP_FORMATTER.format(instant)

            val headersToSign = sortedMapOf<String, String>()
            headersToSign["host"] = hostHeader.trim()
            headersToSign["x-amz-content-sha256"] = payloadHash
            headersToSign["x-amz-date"] = amzDate
            for ((k, v) in extraHeaders) {
                val lower = k.trim().lowercase(Locale.US)
                if (lower.isNotEmpty() && lower != "authorization") {
                    headersToSign[lower] = normalizeHeaderValue(v)
                }
            }

            val canonicalHeaders = buildString {
                for ((k, v) in headersToSign) {
                    append(k).append(':').append(v).append('\n')
                }
            }
            val signedHeaders = headersToSign.keys.joinToString(";")
            val canonicalRequest = buildString {
                append(method.uppercase(Locale.US)).append('\n')
                append(canonicalUri).append('\n')
                append(canonicalQueryString).append('\n')
                append(canonicalHeaders).append('\n')
                append(signedHeaders).append('\n')
                append(payloadHash)
            }
            val credentialScope = "$dateStamp/$region/$service/aws4_request"
            val stringToSign = buildString {
                append("AWS4-HMAC-SHA256\n")
                append(amzDate).append('\n')
                append(credentialScope).append('\n')
                append(sha256Hex(canonicalRequest.toByteArray(Charsets.UTF_8)))
            }
            val kDate = hmacSha256(("AWS4$secretAccessKey").toByteArray(Charsets.UTF_8), dateStamp)
            val kRegion = hmacSha256(kDate, region)
            val kService = hmacSha256(kRegion, service)
            val kSigning = hmacSha256(kService, "aws4_request")
            val signature = toLowerHex(hmacSha256(kSigning, stringToSign))
            val authorization =
                "AWS4-HMAC-SHA256 Credential=$accessKeyId/$credentialScope, SignedHeaders=$signedHeaders, Signature=$signature"

            val out = LinkedHashMap<String, String>(headersToSign.size + 1)
            out.putAll(headersToSign)
            out["Authorization"] = authorization
            return out
        }

        internal fun encodeRfc3986(input: String, encodeSlash: Boolean): String {
            val bytes = input.toByteArray(Charsets.UTF_8)
            val sb = StringBuilder(bytes.size + 8)
            for (b in bytes) {
                val u = b.toInt() and 0xFF
                val isUnreserved = (u in 'A'.code..'Z'.code) ||
                    (u in 'a'.code..'z'.code) ||
                    (u in '0'.code..'9'.code) ||
                    u == '-'.code || u == '_'.code || u == '.'.code || u == '~'.code ||
                    (!encodeSlash && u == '/'.code)
                if (isUnreserved) {
                    sb.append(u.toChar())
                } else {
                    sb.append('%')
                    sb.append(HEX_UPPER[u ushr 4])
                    sb.append(HEX_UPPER[u and 0x0F])
                }
            }
            return sb.toString()
        }

        private fun normalizeHeaderValue(raw: String): String =
            raw.trim().replace(Regex("""\s+"""), " ")

        private fun sha256Hex(bytes: ByteArray): String =
            toLowerHex(MessageDigest.getInstance("SHA-256").digest(bytes))

        private fun sha256HexFile(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return toLowerHex(digest.digest())
        }

        private fun hmacSha256(key: ByteArray, data: String): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data.toByteArray(Charsets.UTF_8))
        }

        private fun toLowerHex(bytes: ByteArray): String {
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = HEX_LOWER[v ushr 4]
                out[i * 2 + 1] = HEX_LOWER[v and 0x0F]
            }
            return String(out)
        }

        private val HEX_UPPER = "0123456789ABCDEF".toCharArray()
        private val HEX_LOWER = "0123456789abcdef".toCharArray()

        private fun isCloudflareR2Endpoint(settings: CloudSyncSettings): Boolean =
            settings.s3Preset == S3ProviderPreset.CLOUDFLARE_R2 ||
                settings.s3Endpoint.contains("r2.cloudflarestorage.com", ignoreCase = true)

        internal fun buildS3HttpException(code: Int, body: String, action: String): IllegalStateException {
            val xmlCode = Regex("""<Code>([^<]+)</Code>""").find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val xmlMsg = Regex("""<Message>([^<]+)</Message>""").find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val friendly = when {
                xmlCode.equals("SignatureDoesNotMatch", ignoreCase = true) ->
                    "签名校验失败，请检查 Secret Key、区域（Region）或 Path-Style 配置"
                xmlCode.equals("InvalidAccessKeyId", ignoreCase = true) ->
                    "Access Key ID 不存在或已失效"
                xmlCode.equals("NoSuchBucket", ignoreCase = true) ->
                    "存储桶不存在，请检查存储桶名称"
                xmlCode.equals("SecondLevelDomainForbidden", ignoreCase = true) ->
                    "该服务商要求关闭「Path-Style 访问」，请在配置中关闭后重试"
                xmlCode.equals("AuthorizationHeaderMalformed", ignoreCase = true) ->
                    "区域（Region）与存储桶所在区域不匹配"
                code == 301 || code == 307 ->
                    "存储桶区域或 Endpoint 发生重定向，请核对 Endpoint 与 Region"
                code == 401 || code == 403 ->
                    "权限不足或密钥有误，请确认 Access Key 具有对象读写权限"
                code == 404 ->
                    "目标存储桶或对象不存在"
                xmlMsg.isNotEmpty() -> xmlMsg.take(100)
                else -> ""
            }
            val suffix = if (friendly.isEmpty()) "" else "：$friendly"
            return IllegalStateException("$action（HTTP $code${if (xmlCode.isNotEmpty()) " $xmlCode" else ""}）$suffix")
        }
    }
}

private fun parseXmlDocumentSafely(xml: String): org.w3c.dom.Document {
    val factory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { isExpandEntityReferences = false }
    }
    return factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
}

private fun firstElementText(parent: Element, localName: String): String? {
    val nodes = parent.getElementsByTagNameNS("*", localName)
    if (nodes.length > 0) {
        return nodes.item(0)?.textContent
    }
    val fallback = parent.getElementsByTagName(localName)
    return if (fallback.length > 0) fallback.item(0)?.textContent else null
}

private fun parseCloudTimestampMillis(raw: String): Long? {
    if (raw.isBlank()) return null
    return runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
        ?: runCatching { ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
}

private fun formatNetworkError(t: Throwable, isCloudflareR2: Boolean): String {
    val r2Hint = if (isCloudflareR2) "（Cloudflare R2 国内直连可能不稳定，可检查代理或改用阿里云 OSS / 腾讯云 COS）" else ""
    return when (t) {
        is UnknownHostException -> "无法解析服务器域名，请检查 Endpoint 拼写与网络连接$r2Hint"
        is SocketTimeoutException -> "连接云端超时，请检查网络$r2Hint"
        is SSLException -> "TLS 安全握手失败，请检查 Endpoint 证书或网络环境$r2Hint"
        is ConnectException -> "无法连接到云端服务器，请检查端口与网络$r2Hint"
        is IOException -> (t.message?.takeIf { it.isNotBlank() } ?: "网络通信异常") + r2Hint
        else -> t.message?.takeIf { it.isNotBlank() } ?: "同步通信失败"
    }
}
