package com.squartor.reader.data

import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageItem
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.StorageStats
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

internal fun BookRepositoryImportAndStorage.calculateStorageStatsImpl(
    repo: BookRepository,
    books: List<BookEntry>? = null,
): StorageStats {
    val resolvedBooks = books ?: repo.loadBooksFast()
    val booksById = resolvedBooks.associateBy { it.id }
    val validBookIds = booksById.keys
    val referencedPaths = HashSet<String>(resolvedBooks.size * 3)
    val perBookDirByCanon = HashMap<String, String>(resolvedBooks.size)
    for (book in resolvedBooks) {
        if (book.bookDir.isNotBlank()) {
            runCatching { File(book.bookDir).canonicalPath }.getOrNull()?.let { canon ->
                referencedPaths.add(canon)
                perBookDirByCanon[canon] = book.id
            }
        }
        if (book.sourcePath.isNotBlank() && !AppContentResolverHolder.isContentUri(book.sourcePath)) {
            runCatching { File(book.sourcePath).canonicalPath }.getOrNull()?.let { referencedPaths.add(it) }
        }
        if (!book.coverPath.isNullOrBlank()) {
            runCatching { File(book.coverPath).canonicalPath }.getOrNull()?.let { referencedPaths.add(it) }
        }
    }

    val visitedFiles = HashSet<String>(1024)
    fun markFileBytes(file: File): Long {
        if (!file.isFile) return 0L
        val canon = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
        if (!visitedFiles.add(canon)) return 0L
        return file.length().coerceAtLeast(0L)
    }

    fun markDirBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        runCatching {
            dir.walkTopDown().forEach { f ->
                if (f.isFile) sum += markFileBytes(f)
            }
        }
        return sum
    }

    var bookFilesBytes = 0L
    var coversAndFontsBytes = 0L
    var tempAndRenderCacheBytes = 0L
    var metadataBytes = 0L
    val perBookPrivateBytes = HashMap<String, Long>(resolvedBooks.size)

    // 1. Valid and orphaned book directories
    for (rootDirFile in candidateBooksRoots(repo)) {
        if (!rootDirFile.exists() || !rootDirFile.isDirectory) continue
        rootDirFile.listFiles()?.forEach { child ->
            if (child.isFile) {
                tempAndRenderCacheBytes += markFileBytes(child)
                return@forEach
            }
            if (!child.isDirectory) return@forEach
            val childCanon = runCatching { child.canonicalPath }.getOrElse { child.absolutePath }
            if (child.name == "custom_covers") {
                coversAndFontsBytes += markDirBytes(child)
                return@forEach
            }
            val matchedBookId = when {
                child.name in validBookIds -> child.name
                childCanon in perBookDirByCanon -> perBookDirByCanon[childCanon]
                else -> null
            }
            if (matchedBookId == null) {
                // Orphaned book directory not referenced by any BookEntry
                tempAndRenderCacheBytes += markDirBytes(child)
                return@forEach
            }

            var thisBookPrivateBytes = 0L
            child.walkTopDown().forEach { f ->
                if (!f.isFile) return@forEach
                val fLen = markFileBytes(f)
                if (fLen <= 0L) return@forEach
                val rel = f.relativeToOrNull(child)?.path?.replace('\\', '/') ?: f.name
                val relLower = rel.lowercase()
                val nameLower = f.name.lowercase()
                val isLegacyCache = relLower.startsWith("epub/") ||
                    relLower.startsWith("reader/") ||
                    relLower.startsWith("txt-reader/") ||
                    relLower.contains("/epub/") ||
                    relLower.contains("/reader/") ||
                    relLower.contains("/txt-reader/")
                when {
                    isLegacyCache -> tempAndRenderCacheBytes += fLen
                    isCoverFileName(nameLower) -> {
                        coversAndFontsBytes += fLen
                        thisBookPrivateBytes += fLen
                    }
                    nameLower == "book.epub" ||
                        nameLower == "book.txt" ||
                        nameLower == "book.pdf" ||
                        nameLower == "book.cbz" ||
                        nameLower == "book.mobi" -> {
                        bookFilesBytes += fLen
                        thisBookPrivateBytes += fLen
                    }
                    nameLower == BookRepository.ANNOTATIONS_FILE_NAME ||
                        nameLower == BookRepository.CHARACTERS_FILE_NAME -> {
                        metadataBytes += fLen
                    }
                    else -> {
                        tempAndRenderCacheBytes += fLen
                    }
                }
            }
            if (thisBookPrivateBytes > 0L) {
                perBookPrivateBytes[matchedBookId] = (perBookPrivateBytes[matchedBookId] ?: 0L) + thisBookPrivateBytes
            }
        }
    }

    // 2. Imported fonts
    for (fontDir in candidateFontsRoots(repo)) {
        if (fontDir.exists()) {
            coversAndFontsBytes += markDirBytes(fontDir)
        }
    }

    // 3. Cache & temporary directories (including code_cache and legacy Flutter temp dirs)
    val cacheDirs = listOfNotNull(
        repo.context.cacheDir,
        repo.context.externalCacheDir,
        runCatching { repo.context.codeCacheDir }.getOrNull(),
        File(repo.context.dataDir, "app_flutter/flutter_assets").takeIf { it.exists() },
        File(repo.context.dataDir, "app_flutter/picked_books").takeIf { it.exists() },
        File(repo.context.dataDir, "app_flutter/open_books").takeIf { it.exists() },
        File(repo.context.dataDir, "app_flutter/temp_books").takeIf { it.exists() },
    )
    for (dir in cacheDirs) {
        tempAndRenderCacheBytes += markDirBytes(dir)
    }

    // 4. Legacy Flutter book directories
    val flutterLegacyDirs = listOf(
        File(repo.context.dataDir, "app_flutter/books"),
        File(repo.context.dataDir, "app_flutter/epub"),
    )
    for (legacyDir in flutterLegacyDirs) {
        if (!legacyDir.exists()) continue
        runCatching {
            legacyDir.walkTopDown().forEach { f ->
                if (!f.isFile) return@forEach
                val fLen = markFileBytes(f)
                if (fLen <= 0L) return@forEach
                val canon = runCatching { f.canonicalPath }.getOrNull()
                if (canon != null && canon in referencedPaths) {
                    bookFilesBytes += fLen
                } else {
                    tempAndRenderCacheBytes += fLen
                }
            }
        }
    }

    // 5. Exhaustive honest audit of ALL remaining files under context.dataDir
    // (shared_prefs, databases, no_backup, files, app_webview, legacy app_flutter leftovers, etc.)
    // Skips native `lib` symlink which Android attributes to App Size, not User Data.
    val dataDir = repo.context.dataDir
    if (dataDir != null && dataDir.exists() && dataDir.isDirectory) {
        val dataDirCanon = runCatching { dataDir.canonicalPath }.getOrElse { dataDir.absolutePath }
        runCatching {
            dataDir.listFiles()?.forEach { topEntry ->
                val name = topEntry.name
                if (name == "lib" || name == "oat") return@forEach
                // Guard against symlinks escaping dataDir
                val entryCanon = runCatching { topEntry.canonicalPath }.getOrNull() ?: return@forEach
                if (entryCanon != dataDirCanon && !entryCanon.startsWith(dataDirCanon + File.separator)) {
                    return@forEach
                }
                if (topEntry.isFile) {
                    metadataBytes += markFileBytes(topEntry)
                } else if (topEntry.isDirectory) {
                    metadataBytes += markDirBytes(topEntry)
                }
            }
        }
    }

    val topLargest = resolvedBooks
        .mapNotNull { book ->
            val occupied = perBookPrivateBytes[book.id] ?: 0L
            if (occupied <= 0L) null else BookStorageItem(
                bookId = book.id,
                title = book.title,
                bytes = occupied,
                storageMode = book.storageMode,
            )
        }
        .sortedByDescending { it.bytes }
        .take(10)

    val stats = StorageStats(
        booksBytes = bookFilesBytes + coversAndFontsBytes,
        cacheBytes = tempAndRenderCacheBytes,
        bookFilesBytes = bookFilesBytes,
        coversAndFontsBytes = coversAndFontsBytes,
        tempAndRenderCacheBytes = tempAndRenderCacheBytes,
        metadataBytes = metadataBytes,
        topLargestBooks = topLargest,
    )
    saveCachedStorageStats(repo, stats)
    return stats
}

internal fun BookRepositoryImportAndStorage.saveCachedStorageStats(repo: BookRepository, stats: StorageStats) {
    runCatching {
        repo.prefs.edit()
            .putLong(PREF_STORAGE_BOOK_FILES, stats.bookFilesBytes)
            .putLong(PREF_STORAGE_COVERS_FONTS, stats.coversAndFontsBytes)
            .putLong(PREF_STORAGE_CACHE, stats.tempAndRenderCacheBytes)
            .putLong(PREF_STORAGE_METADATA, stats.metadataBytes)
            .apply()
    }
}

internal fun BookRepositoryImportAndStorage.runStorageMigrationV2IfNeededImpl(
    repo: BookRepository,
    books: List<BookEntry>,
    commitInPlace: Boolean = true,
): StorageMigrationResult {
    if (repo.prefs.getBoolean(BookRepository.KEY_STORAGE_MIGRATION_V2_DONE, false)) {
        return StorageMigrationResult(updatedBooks = books, booksChanged = false, reclaimedBytes = 0L)
    }

    var reclaimedBytes = 0L
    cleanupTransientPickerCaches(repo, maxAgeMillis = 10 * 60 * 1000L)

    val referencedPaths = HashSet<String>(books.size * 3)
    val referencedBookDirs = HashSet<String>(books.size)
    val validBookIds = HashSet<String>(books.size)
    for (b in books) {
        if (b.id.isNotBlank()) validBookIds.add(b.id)
        if (b.bookDir.isNotBlank()) {
            runCatching { File(b.bookDir).canonicalPath }.getOrNull()?.let {
                referencedBookDirs.add(it)
                referencedPaths.add(it)
            }
        }
        if (b.sourcePath.isNotBlank() && !AppContentResolverHolder.isContentUri(b.sourcePath)) {
            runCatching { File(b.sourcePath).canonicalPath }.getOrNull()?.let { referencedPaths.add(it) }
        }
        if (!b.coverPath.isNullOrBlank()) {
            runCatching { File(b.coverPath).canonicalPath }.getOrNull()?.let { referencedPaths.add(it) }
        }
    }

    val flutterDocDir = File(repo.context.dataDir, "app_flutter")
    if (flutterDocDir.exists()) {
        for (legacyName in listOf("flutter_assets", "open_books", "temp_books", "picked_books")) {
            val legacyDir = File(flutterDocDir, legacyName)
            if (legacyDir.exists()) {
                reclaimedBytes += directoryFileBytes(legacyDir)
                deleteUnreferencedFilesUnder(legacyDir, referencedPaths)
            }
        }
    }

    for (booksDir in candidateBooksRoots(repo)) {
        if (!booksDir.exists() || !booksDir.isDirectory) continue
        booksDir.listFiles()?.filter { it.isDirectory }?.forEach { subDir ->
            if (subDir.name == "custom_covers") return@forEach
            val subCanon = runCatching { subDir.canonicalPath }.getOrElse { subDir.absolutePath }
            val isReferenced = subDir.name in validBookIds || subCanon in referencedBookDirs
            if (!isReferenced) {
                reclaimedBytes += directoryFileBytes(subDir)
                runCatching { subDir.deleteRecursively() }
            } else {
                for (legacySub in listOf("epub", "reader", "txt-reader")) {
                    val target = File(subDir, legacySub)
                    if (target.exists()) {
                        reclaimedBytes += directoryFileBytes(target)
                        runCatching { target.deleteRecursively() }
                    }
                }
                cleanupRedundantBookFiles(subDir)
            }
        }
    }

    var booksChanged = false
    val oldCoversToDelete = mutableListOf<File>()
    val updatedBooks = books.map { book ->
        var current = book
        if (current.fileSizeBytes <= 0L && current.sourcePath.isNotBlank()) {
            if (AppContentResolverHolder.isContentUri(current.sourcePath)) {
                val uriLen = queryContentUriSize(repo, Uri.parse(current.sourcePath))
                if (uriLen > 0L) {
                    current = current.copy(fileSizeBytes = uriLen)
                    booksChanged = true
                }
            } else {
                val srcFile = File(current.sourcePath)
                if (srcFile.exists() && srcFile.isFile) {
                    current = current.copy(fileSizeBytes = srcFile.length().coerceAtLeast(0L))
                    booksChanged = true
                }
            }
        }
        val coverPath = current.coverPath
        if (!coverPath.isNullOrBlank() && current.bookDir.isNotBlank()) {
            val coverFile = File(coverPath)
            val lowerName = coverFile.name.lowercase()
            val isAutoExtracted = !lowerName.startsWith("custom_cover") &&
                (lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png"))
            if (isAutoExtracted && coverFile.exists() && coverFile.isFile && coverFile.length() > 300L * 1024L) {
                val oldLen = coverFile.length()
                val rawBytes = runCatching { coverFile.readBytes() }.getOrNull()
                if (rawBytes != null && rawBytes.isNotEmpty()) {
                    val bookDir = File(current.bookDir)
                    val compressedPath = EpubStreamEngine.compressAndSaveCover(
                        rawBytes = rawBytes,
                        bookDir = bookDir,
                        deleteLegacyOnSuccess = false,
                    )
                    if (compressedPath != null) {
                        val newFile = File(compressedPath)
                        val newDiffersFromOld = runCatching {
                            newFile.canonicalPath != coverFile.canonicalPath
                        }.getOrDefault(true)
                        if (newFile.exists() && newFile.length() > 0L && newFile.length() < oldLen) {
                            reclaimedBytes += (oldLen - newFile.length()).coerceAtLeast(0L)
                            if (newDiffersFromOld) {
                                oldCoversToDelete.add(coverFile)
                            }
                            current = current.copy(coverPath = compressedPath)
                            booksChanged = true
                        } else if (newDiffersFromOld) {
                            runCatching { newFile.delete() }
                        }
                    }
                }
            }
        }
        current
    }

    if (commitInPlace) {
        val saved = if (booksChanged) repo.saveBooksSync(updatedBooks) else true
        if (saved) {
            finalizeStorageMigrationV2(repo, oldCoversToDelete)
        }
    }
    return StorageMigrationResult(
        updatedBooks = updatedBooks,
        booksChanged = booksChanged,
        reclaimedBytes = reclaimedBytes,
        oldCoversToDelete = oldCoversToDelete,
    )
}

internal fun BookRepositoryImportAndStorage.autoReleaseManagedCopiesAllFilesImpl(
    repo: BookRepository,
    books: List<BookEntry>,
    searchRoot: File,
    publicOutputDir: File,
    onProgress: (String) -> Unit = {},
): AutoReleaseManagedResult {
    data class ManagedTarget(
        val book: BookEntry,
        val localCopy: File,
        val sizeBytes: Long,
        var cachedSha256: String? = null,
        var matchedFile: File? = null,
        var movedToPublic: Boolean = false,
    )

    val targets = mutableListOf<ManagedTarget>()
    for (book in books) {
        if (book.bookDir.isBlank()) continue
        val localCopy = File(book.bookDir, book.format.managedFileName())
        if (localCopy.exists() && localCopy.isFile) {
            val len = localCopy.length()
            if (len > 0L) {
                targets.add(ManagedTarget(book = book, localCopy = localCopy, sizeBytes = len))
            }
        }
    }
    if (targets.isEmpty()) {
        return AutoReleaseManagedResult(
            updatedBooks = books,
            relinkedCount = 0,
            movedToPublicCount = 0,
            unmatchedCount = 0,
            totalManagedTargets = 0,
            reclaimedBytes = 0L,
        )
    }

    // Phase 1: Full-storage fast scan matching exact size first, then SHA-256
    val targetsBySize = targets.groupBy { it.sizeBytes }
    val appInternalRootCanon = runCatching { repo.context.filesDir.canonicalPath }.getOrNull()
    val skippedTopDirs = setOf("android", "lost.dir", "miui", "flyme", "system")
    var remainingCount = targets.size
    var relinkedCount = 0

    if (searchRoot.exists() && searchRoot.isDirectory && searchRoot.canRead()) {
        onProgress("正在全盘查找原书…")
        val stack = ArrayDeque<Pair<File, Int>>()
        stack.add(searchRoot to 0)
        while (stack.isNotEmpty() && remainingCount > 0) {
            val (dir, depth) = stack.removeLast()
            if (depth > 8) continue
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            for (child in children) {
                if (remainingCount <= 0) break
                val name = child.name
                if (name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (depth == 0 && name.lowercase() in skippedTopDirs) continue
                    val lower = name.lowercase()
                    if (lower == "cache" || lower == "thumbnails" || lower == "temp") continue
                    if (appInternalRootCanon != null) {
                        val canon = runCatching { child.canonicalPath }.getOrNull()
                        if (canon == appInternalRootCanon) continue
                    }
                    stack.add(child to (depth + 1))
                } else if (child.isFile && child.canRead()) {
                    val size = child.length()
                    val bucket = targetsBySize[size] ?: continue
                    val fmt = inferBookFormatFromName(name)
                    val pending = bucket.filter {
                        it.matchedFile == null && (fmt == null || fmt == it.book.format)
                    }
                    if (pending.isEmpty()) continue
                    for (t in pending) {
                        if (t.cachedSha256 == null) {
                            t.cachedSha256 = runCatching { sha256Hex(t.localCopy) }.getOrNull()
                        }
                    }
                    val candSha = runCatching { sha256Hex(child) }.getOrNull() ?: continue
                    val hits = pending.filter { it.cachedSha256 == candSha }
                    if (hits.isEmpty()) continue
                    for (t in hits) {
                        t.matchedFile = child
                        t.movedToPublic = false
                        relinkedCount++
                        remainingCount--
                    }
                    onProgress("已找到 ${targets.size - remainingCount}/${targets.size} 本原书…")
                }
            }
        }
    }

    // Phase 2: Auto-move remaining unmatched copies (e.g. QQ/WeChat opens) to public Documents/SQuartor/
    var movedToPublicCount = 0
    val stillUnmatched = targets.filter { it.matchedFile == null }
    if (stillUnmatched.isNotEmpty()) {
        if (!publicOutputDir.exists()) {
            runCatching { publicOutputDir.mkdirs() }
        }
        if (publicOutputDir.exists() && publicOutputDir.isDirectory && publicOutputDir.canWrite()) {
            val buf = ByteArray(64 * 1024)
            for ((idx, target) in stillUnmatched.withIndex()) {
                onProgress("正在移出书籍 (${idx + 1}/${stillUnmatched.size})…")
                val ext = target.book.format.name.lowercase()
                val safeBase = target.book.title
                    .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
                    .trim()
                    .ifBlank { "SQuartor_${target.book.id.take(8)}" }
                    .take(80)
                if (target.cachedSha256 == null) {
                    target.cachedSha256 = runCatching { sha256Hex(target.localCopy) }.getOrNull()
                }
                var dest = File(publicOutputDir, "$safeBase.$ext")
                var suffix = 2
                var reuseExisting = false
                while (dest.exists()) {
                    if (dest.isFile && dest.length() == target.sizeBytes) {
                        val existingSha = runCatching { sha256Hex(dest) }.getOrNull()
                        if (existingSha != null && existingSha == target.cachedSha256) {
                            reuseExisting = true
                            break
                        }
                    }
                    dest = File(publicOutputDir, "$safeBase ($suffix).$ext")
                    suffix++
                }
                if (!reuseExisting) {
                    val tmp = File(publicOutputDir, ".${dest.name}.sqtmp")
                    val copied = runCatching {
                        target.localCopy.inputStream().use { input ->
                            tmp.outputStream().use { out ->
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    out.write(buf, 0, n)
                                }
                                out.flush()
                            }
                        }
                        tmp.length() == target.sizeBytes && tmp.renameTo(dest)
                    }.getOrDefault(false)
                    if (!copied) {
                        runCatching { tmp.delete() }
                        continue
                    }
                }
                if (dest.exists() && dest.isFile && dest.canRead() && dest.length() == target.sizeBytes) {
                    target.matchedFile = dest
                    target.movedToPublic = true
                    movedToPublicCount++
                }
            }
        }
    }

    val matchedByBookId = targets.mapNotNull { t ->
        t.matchedFile?.let { f -> t.book.id to (f to t) }
    }.toMap()
    if (matchedByBookId.isEmpty()) {
        return AutoReleaseManagedResult(
            updatedBooks = books,
            relinkedCount = 0,
            movedToPublicCount = 0,
            unmatchedCount = targets.size,
            totalManagedTargets = targets.size,
            reclaimedBytes = 0L,
        )
    }

    val filesToDelete = mutableListOf<File>()
    var reclaimedBytes = 0L
    val updatedBooks = books.map { book ->
        val hit = matchedByBookId[book.id] ?: return@map book
        val (extFile, target) = hit
        filesToDelete.add(target.localCopy)
        reclaimedBytes += target.sizeBytes
        relinkBookToExternalFile(
            book = book,
            externalFile = extFile,
            fileSizeBytes = target.sizeBytes,
            sourceSha256 = target.cachedSha256 ?: runCatching { sha256Hex(extFile) }.getOrNull(),
        )
    }

    return AutoReleaseManagedResult(
        updatedBooks = updatedBooks,
        relinkedCount = relinkedCount,
        movedToPublicCount = movedToPublicCount,
        unmatchedCount = (targets.size - matchedByBookId.size).coerceAtLeast(0),
        totalManagedTargets = targets.size,
        reclaimedBytes = reclaimedBytes,
        localCopiesToDelete = filesToDelete,
    )
}

internal fun BookRepositoryImportAndStorage.inferBookFormatFromName(name: String): BookFormat? {
    val lower = name.lowercase()
    return when {
        lower.endsWith(".epub") -> BookFormat.epub
        lower.endsWith(".cbz") -> BookFormat.cbz
        lower.endsWith(".mobi") || lower.endsWith(".prc") || lower.endsWith(".azw") -> BookFormat.mobi
        lower.endsWith(".pdf") -> BookFormat.pdf
        lower.endsWith(".txt") -> BookFormat.txt
        else -> null
    }
}

internal fun BookRepositoryImportAndStorage.relinkManagedCopiesFromCandidates(
    repo: BookRepository,
    books: List<BookEntry>,
    candidates: List<Triple<Uri, Long, BookFormat?>>,
    onProgress: (String) -> Unit = {},
): RelinkSafTreeResult {
    data class ManagedTarget(
        val book: BookEntry,
        val localCopy: File,
        val sizeBytes: Long,
        var cachedSha256: String? = null,
        var matched: Boolean = false,
    )

    val targets = mutableListOf<ManagedTarget>()
    for (book in books) {
        if (book.bookDir.isBlank()) continue
        val localFileName = book.format.managedFileName()
        val localCopy = File(book.bookDir, localFileName)
        if (localCopy.exists() && localCopy.isFile) {
            val len = localCopy.length()
            if (len > 0L) {
                targets.add(ManagedTarget(book = book, localCopy = localCopy, sizeBytes = len))
            }
        }
    }
    if (targets.isEmpty()) {
        return RelinkSafTreeResult(
            updatedBooks = books,
            matchedCount = 0,
            unmatchedCount = 0,
            totalManagedTargets = 0,
            reclaimedBytes = 0L,
        )
    }

    val targetsBySize = targets.groupBy { it.sizeBytes }
    if (candidates.isEmpty()) {
        return RelinkSafTreeResult(
            updatedBooks = books,
            matchedCount = 0,
            unmatchedCount = targets.size,
            totalManagedTargets = targets.size,
            reclaimedBytes = 0L,
        )
    }

    // Filter candidates to size buckets (querying size if cursor returned <= 0)
    val matchedByBookId = HashMap<String, Pair<String, ManagedTarget>>()
    val totalTargets = targets.size
    var checkedCandidates = 0
    for ((docUri, cursorSize, formatHint) in candidates) {
        if (matchedByBookId.size >= totalTargets) break
        val sizeBytes = if (cursorSize > 0L) cursorSize else queryContentUriSize(repo, docUri)
        if (sizeBytes <= 0L) continue
        val bucket = targetsBySize[sizeBytes] ?: continue
        val remainingInBucket = bucket.filter {
            !it.matched && (formatHint == null || formatHint == it.book.format)
        }
        if (remainingInBucket.isEmpty()) continue

        checkedCandidates++
        onProgress("正在校验书籍 (${matchedByBookId.size}/$totalTargets · 已比对 $checkedCandidates)…")

        // Lazily compute local SHA-256 only for size-matched targets
        for (t in remainingInBucket) {
            if (t.cachedSha256 == null) {
                t.cachedSha256 = runCatching { sha256Hex(t.localCopy) }.getOrNull()
            }
        }
        val candidateSha = runCatching { sha256HexUri(repo, docUri) }.getOrNull() ?: continue
        val matchingTargets = remainingInBucket.filter { it.cachedSha256 == candidateSha }
        if (matchingTargets.isEmpty()) continue

        // Verify direct SAF readability before accepting the relink
        val targetFormat = matchingTargets.first().book.format
        if (!canOpenSafBook(repo, docUri, targetFormat)) continue

        val uriString = docUri.toString()
        for (t in matchingTargets) {
            t.matched = true
            matchedByBookId[t.book.id] = uriString to t
        }
        onProgress("已验证关联 ${matchedByBookId.size}/$totalTargets 本…")
    }

    if (matchedByBookId.isEmpty()) {
        return RelinkSafTreeResult(
            updatedBooks = books,
            matchedCount = 0,
            unmatchedCount = totalTargets,
            totalManagedTargets = totalTargets,
            reclaimedBytes = 0L,
        )
    }

    val filesToDelete = mutableListOf<File>()
    var reclaimedBytes = 0L
    val updatedBooks = books.map { book ->
        val match = matchedByBookId[book.id] ?: return@map book
        val (uriStr, target) = match
        filesToDelete.add(target.localCopy)
        reclaimedBytes += target.sizeBytes
        relinkBookToSafUri(book, uriStr, target.sizeBytes, sourceSha256 = target.cachedSha256)
    }

    return RelinkSafTreeResult(
        updatedBooks = updatedBooks,
        matchedCount = matchedByBookId.size,
        unmatchedCount = (totalTargets - matchedByBookId.size).coerceAtLeast(0),
        totalManagedTargets = totalTargets,
        reclaimedBytes = reclaimedBytes,
        localCopiesToDelete = filesToDelete,
    )
}

internal fun BookRepositoryImportAndStorage.locateMovedBookSourceImpl(
    repo: BookRepository,
    book: BookEntry,
    searchRoot: File? = null,
): BookEntry? {
    if (book.bookDir.isNotBlank()) {
        val localCopy = File(book.bookDir, book.format.managedFileName())
        if (localCopy.exists() && localCopy.isFile && localCopy.canRead() && localCopy.length() > 0L) {
            val sha = book.sourceSha256 ?: runCatching { sha256Hex(localCopy) }.getOrNull()
            return book.copy(
                sourcePath = localCopy.absolutePath,
                storageMode = BookStorageMode.MANAGED_COPY,
                fileSizeBytes = localCopy.length(),
                sourceSha256 = sha,
            )
        }
    }
    if (isBookSourceAccessible(repo, book)) {
        val sha = book.sourceSha256 ?: computeBookSourceSha256(repo, book)
        return if (sha != null && sha != book.sourceSha256) book.copy(sourceSha256 = sha) else book
    }

    val expectedSha = book.sourceSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
    val expectedSize = book.fileSizeBytes
    val expectedNames = buildExpectedFileNamesForMovedBook(book)

    // Phase A: Persisted SAF trees (works without All Files Access)
    val persistedTrees = runCatching {
        repo.context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission && it.uri != null }
            .map { it.uri }
    }.getOrDefault(emptyList())
    if (persistedTrees.isNotEmpty()) {
        val safUniqueSizeMatches = mutableListOf<Pair<Uri, Long>>()
        for (treeUri in persistedTrees) {
            val candidates = runCatching { collectSafTreeBookCandidates(repo, treeUri) }
                .getOrDefault(emptyList())
            for ((docUri, cursorSize, fmt) in candidates) {
                if (fmt != null && fmt != book.format) continue
                val size = if (cursorSize > 0L) cursorSize else queryContentUriSize(repo, docUri)
                if (expectedSize > 0L && size > 0L && size != expectedSize) continue
                if (expectedSha != null) {
                    val candSha = runCatching { sha256HexUri(repo, docUri) }.getOrNull()?.lowercase()
                    if (candSha == expectedSha && canOpenSafBook(repo, docUri, book.format)) {
                        return relinkBookToSafUri(
                            book = book,
                            safUri = docUri.toString(),
                            fileSizeBytes = if (size > 0L) size else expectedSize,
                            sourceSha256 = expectedSha,
                        )
                    }
                } else {
                    val dispName = queryDisplayNameForUri(repo, docUri)?.trim()?.lowercase().orEmpty()
                    if (dispName.isNotEmpty() && dispName in expectedNames && canOpenSafBook(repo, docUri, book.format)) {
                        val sha = runCatching { sha256HexUri(repo, docUri) }.getOrNull()
                        return relinkBookToSafUri(
                            book = book,
                            safUri = docUri.toString(),
                            fileSizeBytes = if (size > 0L) size else expectedSize,
                            sourceSha256 = sha,
                        )
                    }
                    if (expectedSize > 0L && size == expectedSize) {
                        safUniqueSizeMatches.add(docUri to size)
                    }
                }
            }
        }
        if (expectedSha == null && safUniqueSizeMatches.size == 1) {
            val (onlyUri, onlySize) = safUniqueSizeMatches.first()
            if (canOpenSafBook(repo, onlyUri, book.format)) {
                val sha = runCatching { sha256HexUri(repo, onlyUri) }.getOrNull()
                return relinkBookToSafUri(
                    book = book,
                    safUri = onlyUri.toString(),
                    fileSizeBytes = onlySize,
                    sourceSha256 = sha,
                )
            }
        }
    }

    // Phase B: Full external storage scan (when All Files Access is granted)
    if (searchRoot != null && searchRoot.exists() && searchRoot.isDirectory && searchRoot.canRead()) {
        val appInternalRootCanon = runCatching { repo.context.filesDir.canonicalPath }.getOrNull()
        val skippedTopDirs = setOf("android", "lost.dir", "miui", "flyme", "system")
        val uniqueSizeMatches = mutableListOf<File>()
        val stack = ArrayDeque<Pair<File, Int>>()
        stack.add(searchRoot to 0)
        while (stack.isNotEmpty()) {
            val (dir, depth) = stack.removeLast()
            if (depth > 8) continue
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            for (child in children) {
                val name = child.name
                if (name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (depth == 0 && name.lowercase() in skippedTopDirs) continue
                    val lower = name.lowercase()
                    if (lower == "cache" || lower == "thumbnails" || lower == "temp") continue
                    if (appInternalRootCanon != null) {
                        val canon = runCatching { child.canonicalPath }.getOrNull()
                        if (canon == appInternalRootCanon) continue
                    }
                    stack.add(child to (depth + 1))
                } else if (child.isFile && child.canRead()) {
                    val fmt = inferBookFormatFromName(name)
                    if (fmt != book.format) continue
                    val size = child.length()
                    if (size <= 0L) continue
                    if (expectedSize > 0L && size != expectedSize) continue
                    if (expectedSha != null) {
                        val candSha = runCatching { sha256Hex(child) }.getOrNull()?.lowercase()
                        if (candSha == expectedSha) {
                            return relinkBookToExternalFile(
                                book = book,
                                externalFile = child,
                                fileSizeBytes = size,
                                sourceSha256 = expectedSha,
                            )
                        }
                    } else {
                        if (name.lowercase() in expectedNames) {
                            val sha = runCatching { sha256Hex(child) }.getOrNull()
                            return relinkBookToExternalFile(
                                book = book,
                                externalFile = child,
                                fileSizeBytes = size,
                                sourceSha256 = sha,
                            )
                        }
                        if (expectedSize > 0L && size == expectedSize) {
                            uniqueSizeMatches.add(child)
                        }
                    }
                }
            }
        }
        if (expectedSha == null && uniqueSizeMatches.size == 1) {
            val onlyFile = uniqueSizeMatches.first()
            val sha = runCatching { sha256Hex(onlyFile) }.getOrNull()
            return relinkBookToExternalFile(
                book = book,
                externalFile = onlyFile,
                fileSizeBytes = onlyFile.length(),
                sourceSha256 = sha,
            )
        }
    }

    return null
}

internal fun BookRepositoryImportAndStorage.buildExpectedFileNamesForMovedBook(book: BookEntry): Set<String> {
    val out = LinkedHashSet<String>()
    fun addCandidate(raw: String?) {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return
        val decoded = runCatching { Uri.decode(s) }.getOrDefault(s)
        val tail = decoded.substringAfterLast('/').substringAfterLast(':').trim()
        if (tail.isNotEmpty() && !tail.equals(book.format.managedFileName(), ignoreCase = true)) {
            out.add(tail.lowercase())
        }
    }
    addCandidate(book.sourcePath)
    addCandidate(book.sourceUri)
    val ext = book.format.name.lowercase()
    val safeTitle = book.title.trim()
    if (safeTitle.isNotEmpty()) {
        out.add("$safeTitle.$ext".lowercase())
    }
    return out
}

internal fun BookRepositoryImportAndStorage.candidateBooksRoots(repo: BookRepository): List<File> {
    val roots = LinkedHashMap<String, File>()
    val candidates = listOf(
        File(repo.context.dataDir, "app_flutter/squartor/books"),
        File(repo.context.filesDir, "squartor/books"),
        File(repo.rootDir, "books"),
    )
    for (dir in candidates) {
        val key = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
        roots.putIfAbsent(key, dir)
    }
    return roots.values.toList()
}

internal fun BookRepositoryImportAndStorage.candidateFontsRoots(repo: BookRepository): List<File> {
    val roots = LinkedHashMap<String, File>()
    val candidates = listOf(
        File(repo.context.dataDir, "app_flutter/squartor/fonts"),
        File(repo.context.filesDir, "squartor/fonts"),
        File(repo.rootDir, "fonts"),
    )
    for (dir in candidates) {
        val key = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
        roots.putIfAbsent(key, dir)
    }
    return roots.values.toList()
}

internal fun BookRepositoryImportAndStorage.directoryFileBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    var total = 0L
    runCatching {
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length().coerceAtLeast(0L)
        }
    }
    return total
}

internal fun BookRepositoryImportAndStorage.isCoverFileName(lowerName: String): Boolean =
    lowerName == "cover.jpg" ||
        lowerName == "cover.jpeg" ||
        lowerName == "cover.png" ||
        lowerName == "cover.webp" ||
        lowerName.startsWith("custom_cover")

internal fun BookRepositoryImportAndStorage.deleteUnreferencedFilesUnder(dir: File, referencedPaths: Set<String>) {
    if (!dir.exists()) return
    if (referencedPaths.isEmpty()) {
        runCatching { dir.deleteRecursively() }
        return
    }
    runCatching {
        dir.walkBottomUp().forEach { entity ->
            if (entity == dir) return@forEach
            val canon = runCatching { entity.canonicalPath }.getOrNull()
            if (canon != null && canon in referencedPaths) return@forEach
            if (entity.isFile) {
                runCatching { entity.delete() }
            } else if (entity.isDirectory && (entity.listFiles()?.isEmpty() == true)) {
                runCatching { entity.delete() }
            }
        }
        if (dir.listFiles()?.isEmpty() == true) {
            runCatching { dir.delete() }
        }
    }
}

internal fun BookRepositoryImportAndStorage.isValidExternalBookFile(repo: BookRepository, candidate: File, localCopy: File): Boolean {
    if (!candidate.exists() || !candidate.isFile || !candidate.canRead()) return false
    val candCanon = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
    val localCanon = runCatching { localCopy.canonicalPath }.getOrNull()
    if (candCanon == localCanon) return false
    val forbiddenRoots = listOfNotNull(
        repo.context.cacheDir,
        repo.context.externalCacheDir,
        repo.context.filesDir,
        repo.context.dataDir,
    )
    for (root in forbiddenRoots) {
        val rootCanon = runCatching { root.canonicalPath }.getOrNull() ?: continue
        if (candCanon == rootCanon || candCanon.startsWith(rootCanon + File.separator)) {
            return false
        }
    }
    return true
}

internal fun BookRepositoryImportAndStorage.findMatchingExternalFile(repo: BookRepository, book: BookEntry, localCopy: File): File? {
    val sourceFile = book.sourcePath
        .takeIf { it.isNotBlank() && !AppContentResolverHolder.isContentUri(it) }
        ?.let { File(it) }
    if (sourceFile != null && isValidExternalBookFile(repo, sourceFile, localCopy)) {
        return sourceFile
    }
    val uriStr = book.sourceUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val resolvedFromUri = resolveExternalFileFromUri(repo, uriStr) ?: return null
    return resolvedFromUri.takeIf { isValidExternalBookFile(repo, it, localCopy) }
}

internal fun BookRepositoryImportAndStorage.resolveExternalFileFromUri(repo: BookRepository, uriString: String): File? {
    return runCatching {
        val uri = Uri.parse(uriString)
        if (uri.scheme == "file") {
            return uri.path?.let { File(it) }?.takeIf { it.exists() && it.isFile && it.canRead() }
        }
        if (uri.scheme == "content") {
            val docId = if (DocumentsContract.isDocumentUri(repo.context, uri)) {
                DocumentsContract.getDocumentId(uri)
            } else {
                null
            }
            if (docId != null) {
                if (docId.startsWith("raw:")) {
                    return File(docId.removePrefix("raw:")).takeIf { it.exists() && it.isFile && it.canRead() }
                }
                if (uri.authority == "com.android.externalstorage.documents") {
                    val split = docId.split(":")
                    val type = split[0]
                    val rel = if (split.size > 1) split[1] else ""
                    val full = if ("primary".equals(type, ignoreCase = true)) {
                        "${Environment.getExternalStorageDirectory()}/$rel"
                    } else {
                        "/storage/$type/$rel"
                    }
                    return File(full).takeIf { it.exists() && it.isFile && it.canRead() }
                }
            }
        }
        null
    }.getOrNull()
}

internal fun BookRepositoryImportAndStorage.sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16 * 1024)
    file.inputStream().use { input ->
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            digest.update(buf, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal fun BookRepositoryImportAndStorage.sha256HexUri(repo: BookRepository, uri: Uri): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16 * 1024)
    repo.context.contentResolver.openInputStream(uri)?.use { input ->
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            digest.update(buf, 0, read)
        }
    } ?: throw IllegalStateException("Unable to open InputStream for $uri")
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal fun BookRepositoryImportAndStorage.queryDisplayNameForUri(repo: BookRepository, uri: Uri): String? {
    if (uri.scheme == "file") return uri.path?.let { File(it).name }
    return runCatching {
        repo.context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull() ?: uri.lastPathSegment
}

internal fun BookRepositoryImportAndStorage.queryContentUriSize(repo: BookRepository, uri: Uri): Long {
    val fromCursor = runCatching {
        repo.context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
            } else {
                -1L
            }
        } ?: -1L
    }.getOrDefault(-1L)
    if (fromCursor > 0L) return fromCursor
    return runCatching {
        repo.context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            val stat = pfd.statSize
            if (stat > 0L) return@use stat
            FileInputStream(pfd.fileDescriptor).use { fis -> fis.channel.size() }
        } ?: -1L
    }.getOrDefault(-1L)
}

internal fun BookRepositoryImportAndStorage.hasZipMagicUri(repo: BookRepository, uri: Uri): Boolean {
    return runCatching {
        repo.context.contentResolver.openInputStream(uri)?.use { input ->
            val header = ByteArray(4)
            var total = 0
            while (total < 4) {
                val read = input.read(header, total, 4 - total)
                if (read <= 0) break
                total += read
            }
            total == 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        } ?: false
    }.getOrDefault(false)
}

internal fun BookRepositoryImportAndStorage.canReadContentUri(repo: BookRepository, uriString: String): Boolean {
    return runCatching {
        val uri = Uri.parse(uriString)
        repo.context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            pfd.statSize != 0L
        } ?: false
    }.getOrDefault(false)
}

internal fun BookRepositoryImportAndStorage.canOpenSafBook(repo: BookRepository, uri: Uri, format: BookFormat): Boolean {
    return when (format) {
        BookFormat.epub, BookFormat.cbz -> runCatching {
            SafZipReader.open(repo.context.contentResolver, uri).use { reader ->
                reader.entries.isNotEmpty()
            }
        }.getOrDefault(false)
        BookFormat.webComic, BookFormat.webNovel -> true
        BookFormat.txt, BookFormat.pdf, BookFormat.mobi -> runCatching {
            repo.context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis ->
                    fis.channel.size() > 0L
                }
            } ?: false
        }.getOrDefault(false)
    }
}

internal fun BookRepositoryImportAndStorage.collectSafTreeBookCandidates(
    repo: BookRepository,
    treeUri: Uri,
): List<Triple<Uri, Long, BookFormat?>> {
    val out = mutableListOf<Triple<Uri, Long, BookFormat?>>()
    val rootTreeId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
    if (!rootTreeId.isNullOrBlank()) {
        walkSafTreeCursor(repo, treeUri, rootTreeId, out, depth = 0)
    }
    if (out.isEmpty()) {
        val rootDoc = runCatching { DocumentFile.fromTreeUri(repo.context, treeUri) }.getOrNull()
        if (rootDoc != null) {
            walkDocumentFileTree(rootDoc, out, depth = 0)
        }
    }
    return out
}

internal fun BookRepositoryImportAndStorage.walkSafTreeCursor(
    repo: BookRepository,
    treeUri: Uri,
    parentDocId: String,
    out: MutableList<Triple<Uri, Long, BookFormat?>>,
    depth: Int,
) {
    if (depth > 8) return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
    )
    val subDirs = mutableListOf<String>()
    runCatching {
        repo.context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            if (idCol < 0) return@use
            while (cursor.moveToNext()) {
                val docId = cursor.getString(idCol) ?: continue
                val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol)?.lowercase().orEmpty() else ""
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else -1L
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    subDirs.add(docId)
                } else {
                    val lower = name.lowercase()
                    val fmt = when {
                        lower.endsWith(".epub") || mime.contains("epub") -> BookFormat.epub
                        lower.endsWith(".cbz") || mime.contains("comicbook+zip") || mime.contains("x-cbz") -> BookFormat.cbz
                        lower.endsWith(".mobi") || lower.endsWith(".prc") || lower.endsWith(".azw") || mime.contains("mobipocket") -> BookFormat.mobi
                        lower.endsWith(".pdf") || mime.contains("pdf") -> BookFormat.pdf
                        lower.endsWith(".txt") || mime.startsWith("text/") -> BookFormat.txt
                        else -> null
                    }
                    if (fmt != null) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        out.add(Triple(docUri, size, fmt))
                    }
                }
            }
        }
    }
    for (subId in subDirs) {
        walkSafTreeCursor(repo, treeUri, subId, out, depth + 1)
    }
}

internal fun BookRepositoryImportAndStorage.walkDocumentFileTree(
    dir: DocumentFile,
    out: MutableList<Triple<Uri, Long, BookFormat?>>,
    depth: Int,
) {
    if (depth > 8) return
    runCatching {
        for (child in dir.listFiles()) {
            if (child.isDirectory) {
                walkDocumentFileTree(child, out, depth + 1)
            } else if (child.isFile) {
                val lower = child.name?.lowercase().orEmpty()
                val mime = child.type?.lowercase().orEmpty()
                val fmt = when {
                    lower.endsWith(".epub") || mime.contains("epub") -> BookFormat.epub
                    lower.endsWith(".cbz") || mime.contains("comicbook+zip") || mime.contains("x-cbz") -> BookFormat.cbz
                        lower.endsWith(".mobi") || lower.endsWith(".prc") || lower.endsWith(".azw") || mime.contains("mobipocket") -> BookFormat.mobi
                    lower.endsWith(".pdf") || mime.contains("pdf") -> BookFormat.pdf
                    lower.endsWith(".txt") || mime.startsWith("text/") -> BookFormat.txt
                    else -> null
                }
                if (fmt != null) {
                    out.add(Triple(child.uri, child.length(), fmt))
                }
            }
        }
    }
}

internal fun BookRepositoryImportAndStorage.cleanupRedundantBookFiles(bookDir: File) {
    if (!bookDir.exists() || !bookDir.isDirectory) return
    try {
        for (subName in listOf("epub", "reader", "txt-reader")) {
            val subDir = File(bookDir, subName)
            if (subDir.exists()) {
                try {
                    subDir.deleteRecursively()
                } catch (_: Throwable) {
                }
            }
        }
        bookDir.listFiles()?.forEach { entity ->
            if (entity.isFile) {
                val lower = entity.name.lowercase()
                val keep = lower == "cover.jpg" ||
                    lower == "cover.jpeg" ||
                    lower == "cover.png" ||
                    lower == "cover.webp" ||
                    lower.startsWith("custom_cover") ||
                    lower == "book.epub" ||
                    lower == "book.txt" ||
                    lower == "book.pdf" ||
                    lower == "book.cbz" ||
                    lower == "book.mobi" ||
                    lower == BookRepository.ANNOTATIONS_FILE_NAME ||
                    lower == BookRepository.CHARACTERS_FILE_NAME
                if (!keep) {
                    try {
                        entity.delete()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    } catch (_: Throwable) {
    }
}

internal fun BookRepositoryImportAndStorage.hasZipMagic(file: File): Boolean {
    return try {
        file.inputStream().use { input ->
            val header = ByteArray(4)
            val read = input.read(header)
            read == 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }
    } catch (_: Throwable) {
        false
    }
}

internal fun BookRepositoryImportAndStorage.sanitizeFileName(input: String): String {
    return input.replace(Regex("""[\\/:*?"<>|]"""), "_")
}
