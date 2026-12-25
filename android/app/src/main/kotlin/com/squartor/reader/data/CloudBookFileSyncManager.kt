package com.squartor.reader.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CloudSyncSettings
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

enum class CloudBookTransferKind {
    UPLOADING,
    DOWNLOADING,
}

data class CloudBookTransferState(
    val kind: CloudBookTransferKind,
    val progress: Float,
)

data class CloudBookBatchStatus(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val currentTitle: String = "",
    val summaryMessage: String? = null,
)

internal data class CloudBookUploadOutcome(
    val sha256: String,
    val fileSizeBytes: Long,
    val cloudBlobKey: String,
    val cloudCoverKey: String?,
    val deduplicated: Boolean,
)

/**
 * Content-addressed cloud book-file sync engine (Phase 2B):
 * - Deterministic SHA-256 keys (`books/<sha256>.<ext>` and `covers/<sha256>.jpg`) with `HEAD` instant dedup;
 * - Streaming upload/download via [CloudSyncBackend.putFile] / [CloudSyncBackend.getFile] (zero full-file RAM buffer);
 * - On-demand download & local re-hydration preserving book ID, reading progress, bookmarks, shelves, and stats;
 * - Local binary eviction ("仅删本地保留云端") keeping cover art & cloud blob pointer intact.
 */
internal object CloudBookFileSyncManager {

    private const val COVER_MAX_EDGE_PX = 480
    private const val COVER_JPEG_QUALITY = 84
    private const val MAX_COVER_BYTES = 220_000

    fun cloudFileExtension(format: BookFormat): String = when (format) {
        BookFormat.epub -> "epub"
        BookFormat.txt -> "txt"
        BookFormat.pdf -> "pdf"
        BookFormat.cbz -> "cbz"
        BookFormat.mobi -> "mobi"
        BookFormat.webComic, BookFormat.webNovel -> ""
    }

    fun cloudContentType(format: BookFormat): String = when (format) {
        BookFormat.epub -> "application/epub+zip"
        BookFormat.txt -> "text/plain; charset=utf-8"
        BookFormat.pdf -> "application/pdf"
        BookFormat.cbz -> "application/vnd.comicbook+zip"
        BookFormat.mobi -> "application/x-mobipocket-ebook"
        BookFormat.webComic, BookFormat.webNovel -> "application/octet-stream"
    }

    fun cloudBlobKeyFor(sha256: String, format: BookFormat): String {
        val ext = cloudFileExtension(format)
        require(ext.isNotEmpty()) { "Unsupported cloud file format: $format" }
        return "books/${sha256.trim().lowercase(Locale.US)}.$ext"
    }

    fun cloudCoverKeyFor(sha256: String): String =
        "covers/${sha256.trim().lowercase(Locale.US)}.jpg"

    fun isEligibleForAutoUpload(book: BookEntry, settings: CloudSyncSettings): Boolean {
        if (!settings.configured || !settings.syncBookFiles) return false
        if (!book.isLocalFileFormat || book.isCloudOnly) return false
        if (!book.cloudBlobKey.isNullOrBlank()) return false
        val maxBytes = settings.syncBookFilesMaxSizeMb.coerceIn(10, 2048).toLong() * 1024L * 1024L
        if (book.fileSizeBytes > maxBytes) return false
        return true
    }

    fun isOnUnmeteredWifi(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching false
        val activeNetwork = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return@runCatching false
        val hasWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val notMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) || !cm.isActiveNetworkMetered
        hasWifi && hasInternet && notMetered
    }.getOrDefault(false)

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return bytesToLowerHex(digest.digest())
    }

    fun uploadBookFile(
        repo: BookRepository,
        settings: CloudSyncSettings,
        book: BookEntry,
        backend: CloudSyncBackend = CloudSyncBackendFactory.create(settings),
        maxBytesLimit: Long? = null,
        onProgress: ((Float) -> Unit)? = null,
    ): CloudBookUploadOutcome {
        if (!book.isLocalFileFormat) {
            throw IllegalStateException("在线书源书籍无需上传本地文件")
        }
        if (book.isCloudOnly) {
            throw IllegalStateException("该书当前仅保存在云端，本地无文件可上传")
        }
        val prepared = prepareLocalSourceFileForUpload(repo, book)
            ?: throw IllegalStateException("未找到《${book.title}》的本地源文件，请先确认文件可读")
        try {
            val file = prepared.file
            val fileLen = file.length().coerceAtLeast(0L)
            if (fileLen <= 0L) {
                throw IllegalStateException("《${book.title}》本地文件为空，无法上传")
            }
            if (maxBytesLimit != null && fileLen > maxBytesLimit) {
                val limitMb = (maxBytesLimit / (1024L * 1024L)).coerceAtLeast(1L)
                throw IllegalStateException("《${book.title}》超过自动上传单本上限（$limitMb MB）")
            }
            val sha256 = book.sourceSha256?.trim()?.lowercase(Locale.US)?.takeIf { it.length == 64 }
                ?: computeFileSha256(file)
            val blobKey = cloudBlobKeyFor(sha256, book.format)
            val coverKeyCandidate = cloudCoverKeyFor(sha256)

            onProgress?.invoke(0.03f)
            val existingHead = runCatching { backend.headObject(blobKey) }.getOrNull()
            val deduplicated = existingHead?.exists == true &&
                (existingHead.contentLength <= 0L || existingHead.contentLength == fileLen)
            if (!deduplicated) {
                backend.putFile(
                    relativePath = blobKey,
                    file = file,
                    contentType = cloudContentType(book.format),
                    onProgress = { written, total ->
                        if (onProgress != null && total > 0L) {
                            val ratio = (written.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            onProgress(0.05f + ratio * 0.88f)
                        }
                    },
                )
            }
            onProgress?.invoke(0.95f)

            var uploadedCoverKey: String? = book.cloudCoverKey?.takeIf { it.isNotBlank() }
            val hasCustomUserCover = with(BookRepositoryPersistence) {
                isUserEditedCustomCoverPath(book.coverPath)
            }
            if (hasCustomUserCover) {
                runCatching {
                    CloudAssetsSyncManager.uploadCustomCoverIfNeeded(
                        settings = settings,
                        coverPath = book.coverPath,
                        existingCloudCoverKey = uploadedCoverKey,
                        backend = backend,
                    )?.let { uploadedCoverKey = it }
                }
            } else {
                val coverBytes = encodeBookCoverThumbnailJpeg(book.coverPath)
                if (coverBytes != null) {
                    runCatching {
                        val coverHead = runCatching { backend.headObject(coverKeyCandidate) }.getOrNull()
                        if (coverHead?.exists != true) {
                            backend.putObject(
                                relativePath = coverKeyCandidate,
                                bytes = coverBytes,
                                contentType = "image/jpeg",
                            )
                        }
                        uploadedCoverKey = coverKeyCandidate
                    }
                }
            }
            onProgress?.invoke(1f)
            return CloudBookUploadOutcome(
                sha256 = sha256,
                fileSizeBytes = fileLen,
                cloudBlobKey = blobKey,
                cloudCoverKey = uploadedCoverKey,
                deduplicated = deduplicated,
            )
        } finally {
            if (prepared.isTemporary) {
                runCatching { prepared.file.delete() }
            }
        }
    }

    fun downloadCloudCoverIfMissing(
        repo: BookRepository,
        settings: CloudSyncSettings,
        book: BookEntry,
        backend: CloudSyncBackend = CloudSyncBackendFactory.create(settings),
    ): String? {
        val coverKey = book.cloudCoverKey?.trim().orEmpty()
        if (coverKey.isEmpty()) return null
        val existingPath = book.coverPath?.takeIf { it.isNotBlank() }
        if (existingPath != null && File(existingPath).let { it.exists() && it.length() > 0L }) {
            return existingPath
        }
        val dir = if (book.bookDir.isNotBlank()) {
            File(book.bookDir).apply { mkdirs() }
        } else {
            File(repo.booksRootDir, book.id).apply { mkdirs() }
        }
        val target = File(dir, "cloud_cover.jpg")
        val downloaded = runCatching { backend.getObject(coverKey) }.getOrNull() ?: return null
        if (downloaded.bytes.isEmpty() || downloaded.bytes.size > 2 * 1024 * 1024) return null
        val tmp = File(dir, "cloud_cover.jpg.tmp")
        return runCatching {
            tmp.writeBytes(downloaded.bytes)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            if (target.exists() && target.length() > 0L) target.absolutePath else null
        }.getOrNull()
    }

    fun downloadCloudBookAndHydrate(
        repo: BookRepository,
        settings: CloudSyncSettings,
        book: BookEntry,
        backend: CloudSyncBackend = CloudSyncBackendFactory.create(settings),
        onProgress: ((Float) -> Unit)? = null,
    ): BookEntry {
        val blobKey = book.cloudBlobKey?.trim().orEmpty()
        if (blobKey.isEmpty()) {
            throw IllegalStateException("该书未关联云端书籍文件")
        }
        val ext = cloudFileExtension(book.format).ifEmpty { "bin" }
        val cacheRoot = File(repo.context.cacheDir, "cloud_book_downloads").apply { mkdirs() }
        val tempFile = File(cacheRoot, "${book.id}_${System.currentTimeMillis()}.$ext")
        try {
            onProgress?.invoke(0.02f)
            val found = backend.getFile(
                relativePath = blobKey,
                destFile = tempFile,
                onProgress = { read, total ->
                    if (onProgress != null && total > 0L) {
                        val ratio = (read.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        onProgress(0.04f + ratio * 0.84f)
                    }
                },
            )
            if (!found || !tempFile.exists() || tempFile.length() <= 0L) {
                throw IllegalStateException("云端未找到《${book.title}》的书籍文件，可能尚未上传或已被移除")
            }
            val actualSha = computeFileSha256(tempFile)
            val expectedSha = book.sourceSha256?.trim()?.lowercase(Locale.US)?.takeIf { it.length == 64 }
            if (expectedSha != null && actualSha != expectedSha) {
                throw IllegalStateException("云端书籍文件校验失败（SHA-256 不一致），请重新下载")
            }
            onProgress?.invoke(0.92f)
            val hydrated = hydrateExistingBookFromFile(
                repo = repo,
                existingBook = book,
                sourceFile = tempFile,
                verifiedSha256 = actualSha,
            )
            onProgress?.invoke(1f)
            return hydrated
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    /**
     * Imports a downloaded or newly-matched local file directly into [existingBook]'s directory,
     * preserving 100% of its ID, progress, bookmarks, shelves, series assignment, custom cover,
     * and cloud pointers while flipping [BookEntry.isCloudOnly] to `false`.
     */
    fun hydrateExistingBookFromFile(
        repo: BookRepository,
        existingBook: BookEntry,
        sourceFile: File,
        verifiedSha256: String? = null,
    ): BookEntry {
        val bookDir = if (existingBook.bookDir.isNotBlank()) {
            File(existingBook.bookDir).apply { mkdirs() }
        } else {
            File(repo.booksRootDir, existingBook.id).apply { mkdirs() }
        }
        val imported = when (existingBook.format) {
            BookFormat.cbz -> CbzStreamEngine.importCbz(
                sourceFile,
                bookDir,
                existingBook.id,
                storageMode = BookStorageMode.MANAGED_COPY,
                sourceUri = null,
            )
            BookFormat.mobi -> MobiStreamEngine.importMobi(
                sourceFile,
                bookDir,
                existingBook.id,
                storageMode = BookStorageMode.MANAGED_COPY,
                sourceUri = null,
            )
            BookFormat.pdf -> PdfStreamEngine.importPdf(
                sourceFile,
                bookDir,
                existingBook.id,
                storageMode = BookStorageMode.MANAGED_COPY,
                sourceUri = null,
            )
            BookFormat.epub -> EpubStreamEngine.importEpub(
                sourceFile,
                bookDir,
                existingBook.id,
                storageMode = BookStorageMode.MANAGED_COPY,
                sourceUri = null,
            )
            BookFormat.txt -> TxtStreamEngine.importTxt(
                sourceFile,
                bookDir,
                existingBook.id,
                storageMode = BookStorageMode.MANAGED_COPY,
                sourceUri = null,
            )
            BookFormat.webComic, BookFormat.webNovel ->
                throw IllegalStateException("不支持该格式的本地文件还原")
        }
        val safeChapterIdx = if (imported.chapters.isNotEmpty()) {
            existingBook.currentChapterIndex.coerceIn(0, imported.chapters.lastIndex)
        } else {
            existingBook.currentChapterIndex.coerceAtLeast(0)
        }
        val keepExistingCustomCover = with(BookRepositoryPersistence) {
            isUserEditedCustomCoverPath(existingBook.coverPath)
        } && !existingBook.coverPath.isNullOrBlank() && File(existingBook.coverPath).exists()
        val resolvedCover = when {
            keepExistingCustomCover -> existingBook.coverPath
            !imported.coverPath.isNullOrBlank() && File(imported.coverPath).exists() -> imported.coverPath
            !existingBook.coverPath.isNullOrBlank() && File(existingBook.coverPath).exists() -> existingBook.coverPath
            else -> imported.coverPath
        }
        val finalTitle = existingBook.title.takeIf { it.isNotBlank() && it != "未命名书籍" } ?: imported.title
        val finalAuthor = existingBook.author.takeIf { it.isNotBlank() && it != "未知作者" } ?: imported.author
        return existingBook.copy(
            title = finalTitle,
            author = finalAuthor,
            bookDir = imported.bookDir,
            sourcePath = imported.sourcePath,
            chapters = imported.chapters,
            coverPath = resolvedCover,
            currentChapterIndex = safeChapterIdx,
            wordCount = existingBook.wordCount ?: imported.wordCount,
            storageMode = BookStorageMode.MANAGED_COPY,
            sourceUri = null,
            fileSizeBytes = imported.fileSizeBytes.takeIf { it > 0L } ?: existingBook.fileSizeBytes,
            synopsis = existingBook.synopsis ?: imported.synopsis,
            publisher = existingBook.publisher ?: imported.publisher,
            publishDate = existingBook.publishDate ?: imported.publishDate,
            language = existingBook.language ?: imported.language,
            pureTextCharCount = existingBook.pureTextCharCount ?: imported.pureTextCharCount,
            sourceSha256 = verifiedSha256 ?: imported.sourceSha256 ?: existingBook.sourceSha256,
            isCloudOnly = false,
        )
    }

    private data class PreparedLocalFile(
        val file: File,
        val isTemporary: Boolean,
    )

    private fun prepareLocalSourceFileForUpload(repo: BookRepository, book: BookEntry): PreparedLocalFile? {
        val managedCopy = book.bookDir.takeIf { it.isNotBlank() }?.let {
            File(it, book.format.managedFileName())
        }
        if (managedCopy != null && managedCopy.exists() && managedCopy.isFile && managedCopy.length() > 0L) {
            return PreparedLocalFile(file = managedCopy, isTemporary = false)
        }
        val src = book.sourcePath.trim()
        if (src.isNotEmpty() && !AppContentResolverHolder.isContentUri(src)) {
            val direct = File(src)
            if (direct.exists() && direct.isFile && direct.length() > 0L) {
                return PreparedLocalFile(file = direct, isTemporary = false)
            }
        }
        val uriString = when {
            AppContentResolverHolder.isContentUri(src) -> src
            !book.sourceUri.isNullOrBlank() && AppContentResolverHolder.isContentUri(book.sourceUri) -> book.sourceUri
            else -> null
        } ?: return null
        val cacheRoot = File(repo.context.cacheDir, "cloud_book_uploads").apply { mkdirs() }
        val ext = cloudFileExtension(book.format).ifEmpty { "bin" }
        val tempFile = File(cacheRoot, "${book.id}_${System.currentTimeMillis()}.$ext")
        return try {
            val uri = Uri.parse(uriString)
            repo.context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.flush()
                }
            } ?: return null
            if (tempFile.exists() && tempFile.length() > 0L) {
                PreparedLocalFile(file = tempFile, isTemporary = true)
            } else {
                runCatching { tempFile.delete() }
                null
            }
        } catch (_: Throwable) {
            runCatching { tempFile.delete() }
            null
        }
    }

    private fun encodeBookCoverThumbnailJpeg(coverPath: String?): ByteArray? {
        val clean = coverPath?.trim().orEmpty()
        if (clean.isEmpty()) return null
        val file = File(clean)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (maxSide / (sample * 2) >= COVER_MAX_EDGE_PX) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
                if (decoded != null) {
                    val scale = (COVER_MAX_EDGE_PX.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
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
                    val baos = ByteArrayOutputStream()
                    outBmp.compress(Bitmap.CompressFormat.JPEG, COVER_JPEG_QUALITY, baos)
                    outBmp.recycle()
                    baos.toByteArray().takeIf { it.isNotEmpty() && it.size <= MAX_COVER_BYTES }
                } else {
                    null
                }
            } else {
                null
            }
        }.getOrNull() ?: runCatching {
            file.readBytes().takeIf { it.isNotEmpty() && it.size <= MAX_COVER_BYTES }
        }.getOrNull()
    }

    private fun bytesToLowerHex(bytes: ByteArray): String {
        val hex = "0123456789abcdef".toCharArray()
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }
}
