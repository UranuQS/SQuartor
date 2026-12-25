package com.squartor.reader.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONObject

data class CloudSyncedFontMeta(
    val name: String,
    val cloudKey: String,
    val isDirectory: Boolean = false,
    val fileSizeBytes: Long = 0L,
    val importedAtMillis: Long = 0L,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("cloudKey", cloudKey)
        put("isDirectory", isDirectory)
        if (fileSizeBytes > 0L) put("fileSizeBytes", fileSizeBytes)
        if (importedAtMillis > 0L) put("importedAtMillis", importedAtMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject): CloudSyncedFontMeta? {
            val name = obj.optString("name", "").trim()
            val cloudKey = obj.optString("cloudKey", "").trim()
            if (name.isEmpty() || !CloudAssetsSyncManager.isValidCloudFontKey(cloudKey)) return null
            return CloudSyncedFontMeta(
                name = name,
                cloudKey = cloudKey,
                isDirectory = obj.optBoolean("isDirectory", cloudKey.endsWith(".zip", ignoreCase = true)),
                fileSizeBytes = obj.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
                importedAtMillis = obj.optLong("importedAtMillis", 0L).coerceAtLeast(0L),
            )
        }
    }
}

internal data class CloudFontUploadOutcome(
    val cloudKey: String,
    val isDirectory: Boolean,
    val fileSizeBytes: Long,
    val deduplicated: Boolean,
)

data class CloudStorageUsageReport(
    val totalBytes: Long = 0L,
    val booksBytes: Long = 0L,
    val booksCount: Int = 0,
    val coversBytes: Long = 0L,
    val coversCount: Int = 0,
    val fontsBytes: Long = 0L,
    val fontsCount: Int = 0,
    val orphanKeys: List<String> = emptyList(),
    val orphanBytes: Long = 0L,
    val supportsListing: Boolean = true,
    val inspectedAtMillis: Long = System.currentTimeMillis(),
)

/**
 * Cloud Sync Phase 2C engine:
 * 1. Content-addressed custom cover sync (`covers/custom_<sha256>.jpg`) for both local & online books.
 * 2. Content-addressed custom UI & reader font sync (`fonts/<sha256>.<ext>` or deterministic canonical ZIP
 *    `fonts/<sha256>.zip` for multi-weight font families) with SHA-256 verification and Zip-Slip defense.
 * 3. Cloud storage usage breakdown & conservative orphan blob cleanup (union of local + latest remote
 *    references plus 5-minute in-flight upload grace window; never touches `squartor-sync-v1.json`).
 */
internal object CloudAssetsSyncManager {

    const val CUSTOM_COVER_KEY_PREFIX = "covers/custom_"
    private const val CUSTOM_COVER_MAX_EDGE_PX = 720
    private const val CUSTOM_COVER_JPEG_QUALITY = 88
    private const val MAX_CUSTOM_COVER_BYTES = 480_000
    private const val MAX_DOWNLOAD_COVER_BYTES = 2 * 1024 * 1024

    const val MAX_FONT_UPLOAD_BYTES = 60L * 1024L * 1024L
    const val MAX_FONT_ZIP_EXTRACTED_BYTES = 100L * 1024L * 1024L
    const val MAX_FONT_ZIP_ENTRIES = 64
    const val ORPHAN_GRACE_WINDOW_MILLIS = 5L * 60L * 1000L

    private val CUSTOM_COVER_KEY_REGEX = Regex("""^covers/custom_([0-9a-f]{64})\.jpg$""")
    private val CLOUD_FONT_KEY_REGEX = Regex("""^fonts/([0-9a-f]{64})\.(ttf|otf|ttc|woff2|woff|zip)$""")
    private val ALLOWED_SINGLE_FONT_EXTS = setOf("ttf", "otf", "ttc", "woff2", "woff")
    private val MANAGED_BLOB_PREFIXES = listOf("books/", "covers/", "fonts/")

    fun isCustomCloudCoverKey(key: String?): Boolean {
        val clean = key?.trim().orEmpty()
        return clean.startsWith(CUSTOM_COVER_KEY_PREFIX) && CUSTOM_COVER_KEY_REGEX.matches(clean)
    }

    fun isValidCloudFontKey(key: String?): Boolean {
        val clean = key?.trim().orEmpty()
        return CLOUD_FONT_KEY_REGEX.matches(clean)
    }

    fun customCoverLocalFileName(coverKey: String): String {
        val match = CUSTOM_COVER_KEY_REGEX.matchEntire(coverKey.trim())
        val sha12 = match?.groupValues?.getOrNull(1)?.take(12) ?: sha256Hex(coverKey.toByteArray(Charsets.UTF_8)).take(12)
        return "custom_cover_cloud_$sha12.jpg"
    }

    fun fontDeletionTombstoneKeys(font: ImportedFont): List<String> = buildList(2) {
        val key = font.cloudKey?.trim().orEmpty()
        if (isValidCloudFontKey(key)) add(key)
        val normName = normalizeFontNameKey(font.name)
        if (normName.isNotEmpty()) add("name::$normName")
    }

    fun fontDeletionTombstoneKeys(meta: CloudSyncedFontMeta): List<String> = buildList(2) {
        val key = meta.cloudKey.trim()
        if (isValidCloudFontKey(key)) add(key)
        val normName = normalizeFontNameKey(meta.name)
        if (normName.isNotEmpty()) add("name::$normName")
    }

    fun isManagedBlobKey(key: String): Boolean {
        val clean = key.trim().trimStart('/')
        if (clean.isEmpty() || clean == BookRepository.SYNC_FILE_NAME) return false
        if (clean.contains("..") || clean.endsWith("/")) return false
        return MANAGED_BLOB_PREFIXES.any { clean.startsWith(it) }
    }

    fun encodeCustomCoverJpeg(coverPath: String?): ByteArray? {
        val clean = coverPath?.trim().orEmpty()
        if (clean.isEmpty()) return null
        val file = File(clean)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val decodedBytes = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (maxSide / (sample * 2) >= CUSTOM_COVER_MAX_EDGE_PX) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
                if (decoded != null) {
                    val scale = (CUSTOM_COVER_MAX_EDGE_PX.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
                        .coerceAtMost(1f)
                    val outBmp = if (scale < 0.99f) {
                        val tw = (decoded.width * scale).toInt().coerceAtLeast(1)
                        val th = (decoded.height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(decoded, tw, th, true).also {
                            if (it !== decoded) decoded.recycle()
                        }
                    } else {
                        decoded
                    }
                    var quality = CUSTOM_COVER_JPEG_QUALITY
                    var encoded: ByteArray? = null
                    while (quality >= 64) {
                        val baos = ByteArrayOutputStream()
                        outBmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                        val bytes = baos.toByteArray()
                        if (bytes.isNotEmpty() && bytes.size <= MAX_CUSTOM_COVER_BYTES) {
                            encoded = bytes
                            break
                        }
                        quality -= 8
                    }
                    outBmp.recycle()
                    encoded
                } else {
                    null
                }
            } else {
                null
            }
        }.getOrNull()
        return decodedBytes ?: runCatching {
            file.readBytes().takeIf { it.isNotEmpty() && it.size <= MAX_CUSTOM_COVER_BYTES }
        }.getOrNull()
    }

    fun uploadCustomCoverIfNeeded(
        settings: CloudSyncSettings,
        coverPath: String?,
        existingCloudCoverKey: String? = null,
        backend: CloudSyncBackend = CloudSyncBackendFactory.create(settings),
    ): String? {
        if (!settings.configured) return null
        val bytes = encodeCustomCoverJpeg(coverPath) ?: return null
        val sha256 = sha256Hex(bytes)
        val key = "${CUSTOM_COVER_KEY_PREFIX}$sha256.jpg"
        if (existingCloudCoverKey?.trim() == key) {
            return key
        }
        val head = runCatching { backend.headObject(key) }.getOrNull()
        val existsMatching = head?.exists == true &&
            (head.contentLength <= 0L || head.contentLength == bytes.size.toLong())
        if (!existsMatching) {
            backend.putObject(
                relativePath = key,
                bytes = bytes,
                contentType = "image/jpeg",
            )
        }
        return key
    }

    fun downloadCustomCloudCover(
        booksRootDir: File,
        book: BookEntry,
        coverKey: String,
        backend: CloudSyncBackend,
    ): String? {
        val cleanKey = coverKey.trim()
        if (!isCustomCloudCoverKey(cleanKey)) return null
        val targetDir = when {
            book.bookDir.isNotBlank() -> File(book.bookDir).apply { mkdirs() }
            else -> File(File(booksRootDir, "custom_covers"), book.id).apply { mkdirs() }
        }
        val expectedName = customCoverLocalFileName(cleanKey)
        val target = File(targetDir, expectedName)
        if (target.isFile && target.length() > 0L) {
            cleanupStaleCloudCustomCovers(targetDir, keepFileName = expectedName)
            return target.absolutePath
        }
        val downloaded = runCatching { backend.getObject(cleanKey) }.getOrNull() ?: return null
        if (downloaded.bytes.isEmpty() || downloaded.bytes.size > MAX_DOWNLOAD_COVER_BYTES) return null
        val expectedSha = CUSTOM_COVER_KEY_REGEX.matchEntire(cleanKey)?.groupValues?.getOrNull(1)
        if (expectedSha != null && sha256Hex(downloaded.bytes) != expectedSha) {
            return null
        }
        val tmp = File(targetDir, "$expectedName.tmp")
        return runCatching {
            tmp.writeBytes(downloaded.bytes)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            if (target.isFile && target.length() > 0L) {
                cleanupStaleCloudCustomCovers(targetDir, keepFileName = expectedName)
                target.absolutePath
            } else {
                null
            }
        }.getOrNull()
    }

    fun downloadCustomCloudCover(
        repo: BookRepository,
        book: BookEntry,
        coverKey: String,
        backend: CloudSyncBackend,
    ): String? = downloadCustomCloudCover(
        booksRootDir = repo.booksRootDir,
        book = book,
        coverKey = coverKey,
        backend = backend,
    )

    private fun cleanupStaleCloudCustomCovers(dir: File, keepFileName: String) {
        runCatching {
            dir.listFiles()?.forEach { child ->
                if (!child.isFile) return@forEach
                val lower = child.name.lowercase(Locale.US)
                if (child.name != keepFileName &&
                    (lower.startsWith("custom_cover_cloud_") || lower.startsWith("custom_cover_synced"))
                ) {
                    runCatching { child.delete() }
                }
            }
        }
    }

    /**
     * Packages a multi-weight font directory into a deterministic canonical ZIP (lexicographically sorted
     * entries with fixed epoch timestamp `0L`) so identical font families on two devices always produce
     * the exact same SHA-256 cloud key.
     */
    fun buildCanonicalFontDirectoryZip(fontDir: File, destZip: File): Long {
        if (!fontDir.exists() || !fontDir.isDirectory) {
            throw IllegalStateException("字体目录不存在")
        }
        val baseCanon = fontDir.canonicalPath
        val files = ArrayList<Pair<String, File>>()
        var totalRawBytes = 0L

        fun walk(dir: File) {
            val children = dir.listFiles()?.sortedBy { it.name } ?: return
            for (child in children) {
                if (child.name.startsWith(".") || child.name.endsWith(".tmp", ignoreCase = true)) continue
                if (child.isDirectory) {
                    walk(child)
                } else if (child.isFile && child.length() > 0L) {
                    val childCanon = child.canonicalPath
                    if (!childCanon.startsWith(baseCanon + File.separator)) continue
                    val rel = childCanon.removePrefix(baseCanon + File.separator).replace(File.separatorChar, '/')
                    totalRawBytes += child.length()
                    if (totalRawBytes > MAX_FONT_UPLOAD_BYTES) {
                        throw IllegalStateException("自定义字体超过 60 MB 云同步上限")
                    }
                    files.add(rel to child)
                }
            }
        }
        walk(fontDir)
        if (files.isEmpty()) {
            throw IllegalStateException("字体目录为空")
        }
        files.sortBy { it.first }
        destZip.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(destZip))).use { zos ->
            val buf = ByteArray(64 * 1024)
            for ((relPath, srcFile) in files) {
                val entry = ZipEntry(relPath).apply {
                    time = 0L
                }
                zos.putNextEntry(entry)
                FileInputStream(srcFile).use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        zos.write(buf, 0, read)
                    }
                }
                zos.closeEntry()
            }
            zos.flush()
        }
        return totalRawBytes
    }

    fun extractFontDirectoryZipSafely(zipFile: File, destDir: File): Boolean {
        if (!zipFile.exists() || !zipFile.isFile || zipFile.length() <= 0L) return false
        val parent = destDir.parentFile ?: return false
        parent.mkdirs()
        val staging = File(parent, "${destDir.name}.staging_${System.nanoTime()}")
        if (!staging.mkdirs()) return false
        val stagingCanon = staging.canonicalPath
        var extractedCount = 0
        var totalExtractedBytes = 0L
        try {
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    try {
                        val entryName = entry.name.replace('\\', '/').trimStart('/')
                        if (entryName.isEmpty() || entryName.contains("..")) {
                            throw SecurityException("Illegal font zip entry: ${entry.name}")
                        }
                        if (entry.isDirectory) continue
                        extractedCount++
                        if (extractedCount > MAX_FONT_ZIP_ENTRIES) {
                            throw SecurityException("Too many entries in font archive")
                        }
                        val outFile = File(staging, entryName)
                        val outCanon = outFile.canonicalPath
                        if (!outCanon.startsWith(stagingCanon + File.separator)) {
                            throw SecurityException("Zip-Slip blocked for font archive entry: ${entry.name}")
                        }
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { out ->
                            while (true) {
                                val read = zis.read(buf)
                                if (read <= 0) break
                                totalExtractedBytes += read
                                if (totalExtractedBytes > MAX_FONT_ZIP_EXTRACTED_BYTES) {
                                    throw SecurityException("Font archive exceeds uncompressed size limit")
                                }
                                out.write(buf, 0, read)
                            }
                            out.flush()
                        }
                    } finally {
                        zis.closeEntry()
                    }
                }
            }
            if (extractedCount <= 0) return false
            if (destDir.exists()) {
                destDir.deleteRecursively()
            }
            if (!staging.renameTo(destDir)) {
                staging.copyRecursively(destDir, overwrite = true)
                staging.deleteRecursively()
            }
            return destDir.exists() && destDir.isDirectory
        } catch (_: Throwable) {
            runCatching { staging.deleteRecursively() }
            return false
        } finally {
            if (staging.exists()) {
                runCatching { staging.deleteRecursively() }
            }
        }
    }

    fun uploadFontToCloud(
        cacheDir: File,
        font: ImportedFont,
        backend: CloudSyncBackend,
    ): CloudFontUploadOutcome? {
        val cleanPath = font.path.trim()
        if (cleanPath.isEmpty()) return null
        val source = File(cleanPath)
        if (!source.exists()) return null

        if (source.isFile) {
            val fileLen = source.length()
            if (fileLen <= 0L || fileLen > MAX_FONT_UPLOAD_BYTES) return null
            val rawExt = source.extension.lowercase(Locale.US)
            val ext = if (rawExt in ALLOWED_SINGLE_FONT_EXTS) rawExt else "ttf"
            val sha256 = CloudBookFileSyncManager.computeFileSha256(source)
            val key = "fonts/$sha256.$ext"
            val head = runCatching { backend.headObject(key) }.getOrNull()
            val deduplicated = head?.exists == true &&
                (head.contentLength <= 0L || head.contentLength == fileLen)
            if (!deduplicated) {
                backend.putFile(
                    relativePath = key,
                    file = source,
                    contentType = fontContentType(ext),
                )
            }
            return CloudFontUploadOutcome(
                cloudKey = key,
                isDirectory = false,
                fileSizeBytes = fileLen,
                deduplicated = deduplicated,
            )
        }

        if (source.isDirectory) {
            val uploadCache = File(cacheDir, "cloud_font_uploads").apply { mkdirs() }
            val tempZip = File(uploadCache, "font_${System.nanoTime()}.zip")
            try {
                buildCanonicalFontDirectoryZip(source, tempZip)
                val zipLen = tempZip.length()
                if (zipLen <= 0L || zipLen > MAX_FONT_UPLOAD_BYTES) return null
                val sha256 = CloudBookFileSyncManager.computeFileSha256(tempZip)
                val key = "fonts/$sha256.zip"
                val head = runCatching { backend.headObject(key) }.getOrNull()
                val deduplicated = head?.exists == true &&
                    (head.contentLength <= 0L || head.contentLength == zipLen)
                if (!deduplicated) {
                    backend.putFile(
                        relativePath = key,
                        file = tempZip,
                        contentType = "application/zip",
                    )
                }
                return CloudFontUploadOutcome(
                    cloudKey = key,
                    isDirectory = true,
                    fileSizeBytes = zipLen,
                    deduplicated = deduplicated,
                )
            } finally {
                runCatching { tempZip.delete() }
            }
        }
        return null
    }

    fun uploadFontToCloud(
        repo: BookRepository,
        font: ImportedFont,
        backend: CloudSyncBackend,
    ): CloudFontUploadOutcome? = uploadFontToCloud(
        cacheDir = repo.context.cacheDir,
        font = font,
        backend = backend,
    )

    fun downloadFontFromCloud(
        fontsRootDir: File,
        cacheDir: File,
        meta: CloudSyncedFontMeta,
        backend: CloudSyncBackend,
    ): ImportedFont? {
        val match = CLOUD_FONT_KEY_REGEX.matchEntire(meta.cloudKey.trim()) ?: return null
        val expectedSha = match.groupValues[1]
        val ext = match.groupValues[2].lowercase(Locale.US)
        val sha8 = expectedSha.take(8)
        val safeBase = sanitizeFontFileName(meta.name).ifBlank { "font" }
        fontsRootDir.mkdirs()

        val downloadCache = File(cacheDir, "cloud_font_downloads").apply { mkdirs() }
        val tempFile = File(downloadCache, "${safeBase}_${sha8}_${System.nanoTime()}.$ext")
        try {
            val found = backend.getFile(relativePath = meta.cloudKey.trim(), destFile = tempFile)
            if (!found || !tempFile.isFile || tempFile.length() <= 0L || tempFile.length() > MAX_FONT_UPLOAD_BYTES) {
                return null
            }
            val actualSha = CloudBookFileSyncManager.computeFileSha256(tempFile)
            if (actualSha != expectedSha) {
                return null
            }
            if (meta.isDirectory || ext == "zip") {
                val targetDir = File(fontsRootDir, "${safeBase}_$sha8")
                if (!extractFontDirectoryZipSafely(tempFile, targetDir)) {
                    return null
                }
                return ImportedFont(
                    name = meta.name,
                    path = targetDir.absolutePath,
                    cloudKey = meta.cloudKey.trim(),
                    importedAtMillis = meta.importedAtMillis,
                )
            } else {
                val targetFile = File(fontsRootDir, "${safeBase}_$sha8.$ext")
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                if (!targetFile.isFile || targetFile.length() <= 0L) return null
                return ImportedFont(
                    name = meta.name,
                    path = targetFile.absolutePath,
                    cloudKey = meta.cloudKey.trim(),
                    importedAtMillis = meta.importedAtMillis,
                )
            }
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    fun downloadFontFromCloud(
        repo: BookRepository,
        meta: CloudSyncedFontMeta,
        backend: CloudSyncBackend,
    ): ImportedFont? = downloadFontFromCloud(
        fontsRootDir = repo.fontsRootDir,
        cacheDir = repo.context.cacheDir,
        meta = meta,
        backend = backend,
    )

    fun collectReferencedCloudKeys(
        localBooks: List<BookEntry>,
        localFonts: List<ImportedFont>,
        pendingLocalBooks: List<JSONObject> = emptyList(),
        remotePayload: JSONObject? = null,
    ): Set<String> {
        val refs = HashSet<String>(localBooks.size * 2 + localFonts.size + 16)
        fun addIfManaged(raw: String?) {
            val clean = raw?.trim().orEmpty()
            if (clean.isNotEmpty() && isManagedBlobKey(clean)) {
                refs.add(clean)
            }
        }
        for (book in localBooks) {
            addIfManaged(book.cloudBlobKey)
            addIfManaged(book.cloudCoverKey)
        }
        for (font in localFonts) {
            addIfManaged(font.cloudKey)
        }
        for (pending in pendingLocalBooks) {
            addIfManaged(pending.optString("cloudBlobKey", "").takeIf { !pending.isNull("cloudBlobKey") })
            addIfManaged(pending.optString("cloudCoverKey", "").takeIf { !pending.isNull("cloudCoverKey") })
        }
        if (remotePayload != null) {
            fun collectBooksArray(arrName: String) {
                val arr = remotePayload.optJSONArray(arrName) ?: return
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    addIfManaged(obj.optString("cloudBlobKey", "").takeIf { !obj.isNull("cloudBlobKey") })
                    addIfManaged(obj.optString("cloudCoverKey", "").takeIf { !obj.isNull("cloudCoverKey") })
                }
            }
            collectBooksArray("books")
            collectBooksArray("recentTransientBooks")
            remotePayload.optJSONArray("fonts")?.let { fontsArr ->
                for (i in 0 until fontsArr.length()) {
                    val obj = fontsArr.optJSONObject(i) ?: continue
                    addIfManaged(obj.optString("cloudKey", "").takeIf { !obj.isNull("cloudKey") })
                }
            }
            addIfManaged(
                remotePayload.optString("activeAppFontCloudKey", "")
                    .takeIf { !remotePayload.isNull("activeAppFontCloudKey") },
            )
            addIfManaged(
                remotePayload.optString("activeReaderFontCloudKey", "")
                    .takeIf { !remotePayload.isNull("activeReaderFontCloudKey") },
            )
        }
        return refs
    }

    fun inspectCloudStorageUsage(
        settings: CloudSyncSettings,
        localBooks: List<BookEntry>,
        localFonts: List<ImportedFont>,
        pendingLocalBooks: List<JSONObject> = emptyList(),
        backend: CloudSyncBackend = CloudSyncBackendFactory.create(settings),
        nowMillis: Long = System.currentTimeMillis(),
    ): CloudStorageUsageReport {
        if (!settings.configured) {
            throw IllegalStateException(settings.missingConfigHint)
        }
        // Step 1: Fetch the latest remote manifest first; abort if network/auth fails so we
        // NEVER misclassify another device's active blobs as orphans.
        val remoteDownload = backend.getObject(BookRepository.SYNC_FILE_NAME)
        val remotePayload = remoteDownload?.bytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
            JSONObject(String(bytes, Charsets.UTF_8))
        }

        // Step 2: List managed prefixes (`books/`, `covers/`, `fonts/`).
        val objectsByKey = LinkedHashMap<String, CloudObjectSummary>()
        try {
            for (prefix in MANAGED_BLOB_PREFIXES) {
                for (summary in backend.listObjects(prefix)) {
                    val rel = summary.relativePath.trim().trimStart('/')
                    if (isManagedBlobKey(rel)) {
                        objectsByKey[rel] = summary.copy(relativePath = rel)
                    }
                }
            }
        } catch (_: UnsupportedOperationException) {
            return CloudStorageUsageReport(
                supportsListing = false,
                inspectedAtMillis = nowMillis,
            )
        }

        // Step 3: Compute breakdown + conservative orphan set (local U remote refs + 5-min grace window).
        val referenced = collectReferencedCloudKeys(
            localBooks = localBooks,
            localFonts = localFonts,
            pendingLocalBooks = pendingLocalBooks,
            remotePayload = remotePayload,
        )
        var booksBytes = 0L
        var booksCount = 0
        var coversBytes = 0L
        var coversCount = 0
        var fontsBytes = 0L
        var fontsCount = 0
        val orphanKeys = ArrayList<String>()
        var orphanBytes = 0L

        for ((key, obj) in objectsByKey) {
            val size = obj.sizeBytes.coerceAtLeast(0L)
            when {
                key.startsWith("books/") -> {
                    booksBytes += size
                    booksCount++
                }
                key.startsWith("covers/") -> {
                    coversBytes += size
                    coversCount++
                }
                key.startsWith("fonts/") -> {
                    fontsBytes += size
                    fontsCount++
                }
            }
            val inGraceWindow = obj.lastModifiedMillis != null &&
                (nowMillis - obj.lastModifiedMillis) < ORPHAN_GRACE_WINDOW_MILLIS
            if (key !in referenced && !inGraceWindow) {
                orphanKeys.add(key)
                orphanBytes += size
            }
        }

        val manifestBytes = remoteDownload?.bytes?.size?.toLong() ?: 0L
        val totalBytes = booksBytes + coversBytes + fontsBytes + manifestBytes
        return CloudStorageUsageReport(
            totalBytes = totalBytes,
            booksBytes = booksBytes,
            booksCount = booksCount,
            coversBytes = coversBytes,
            coversCount = coversCount,
            fontsBytes = fontsBytes,
            fontsCount = fontsCount,
            orphanKeys = orphanKeys,
            orphanBytes = orphanBytes,
            supportsListing = true,
            inspectedAtMillis = nowMillis,
        )
    }

    fun deleteCloudOrphanObjects(
        orphanKeys: List<String>,
        backend: CloudSyncBackend,
    ): Pair<Int, Int> {
        var deleted = 0
        var failed = 0
        for (rawKey in orphanKeys) {
            val key = rawKey.trim().trimStart('/')
            if (!isManagedBlobKey(key)) continue
            val ok = runCatching { backend.deleteObject(key) }.getOrNull()
            if (ok != null) {
                deleted++
            } else {
                failed++
            }
        }
        return deleted to failed
    }

    fun computeFontStorageSizeBytes(path: String): Long {
        val file = File(path.trim())
        if (!file.exists()) return 0L
        if (file.isFile) return file.length().coerceAtLeast(0L)
        if (file.isDirectory) {
            return file.walkTopDown().filter { it.isFile }.sumOf { it.length().coerceAtLeast(0L) }
        }
        return 0L
    }

    private fun fontContentType(ext: String): String = when (ext.lowercase(Locale.US)) {
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "ttc" -> "font/collection"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }

    private fun normalizeFontNameKey(name: String): String =
        name.trim().lowercase(Locale.US).replace(Regex("""\s+"""), " ")

    private fun sanitizeFontFileName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("""[\\/:*?"<>|\s]+"""), "_").trim('_')
        return cleaned.take(40)
    }

    internal fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = "0123456789abcdef".toCharArray()
        val out = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }
}
