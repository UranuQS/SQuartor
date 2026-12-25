package com.squartor.reader.data

import android.net.Uri
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.StorageStats
import java.io.File

/**
 * EPUB/TXT import pipeline, managed copy vs SAF linked-URI storage management, custom cover/font
 * file storage, exhaustive disk usage auditing, cache/orphan cleanup, Storage Migration V2,
 * redundant copy reclamation, SAF tree relinking, and book path repair backing [BookRepository].
 */
internal object BookRepositoryImportAndStorage {

    fun isTransientPickerCacheFile(repo: BookRepository, file: File): Boolean {
        val canon = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
        for (cacheRoot in listOfNotNull(repo.context.cacheDir, repo.context.externalCacheDir)) {
            val rootCanon = runCatching { cacheRoot.canonicalPath }.getOrElse { cacheRoot.absolutePath }
            val pickedBooksPrefix = rootCanon + File.separator + "picked_books" + File.separator
            val pickedFontsPrefix = rootCanon + File.separator + "picked_fonts" + File.separator
            if (canon.startsWith(pickedBooksPrefix) || canon.startsWith(pickedFontsPrefix)) {
                return true
            }
        }
        return false
    }

    fun importBookFile(
        repo: BookRepository,
        file: File,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
    ): BookEntry? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val lowerName = file.name.lowercase()
        val isCbz = lowerName.endsWith(".cbz")
        val isMobi = !isCbz && (lowerName.endsWith(".mobi") || lowerName.endsWith(".prc") || lowerName.endsWith(".azw") ||
            (!lowerName.endsWith(".epub") && !lowerName.endsWith(".pdf") && !lowerName.endsWith(".txt") && MobiStreamEngine.hasMobiMagic(file)))
        val isPdf = !isCbz && !isMobi && (lowerName.endsWith(".pdf") ||
            (!lowerName.endsWith(".epub") && !lowerName.endsWith(".txt") && PdfStreamEngine.hasPdfMagic(file)))
        val isEpub = !isCbz && !isMobi && !isPdf && (lowerName.endsWith(".epub") || (!lowerName.endsWith(".txt") && hasZipMagic(file)))
        val isTxt = !isCbz && !isMobi && !isPdf && !isEpub && lowerName.endsWith(".txt")
        if (!isEpub && !isTxt && !isPdf && !isCbz && !isMobi) return null

        val effectiveMode = if (isTransientPickerCacheFile(repo, file)) {
            BookStorageMode.MANAGED_COPY
        } else {
            storageMode
        }
        val id = BookRepository.newBookId()
        val bookDir = File(repo.booksRootDir, id).apply { mkdirs() }
        return try {
            val entry = when {
                isCbz -> CbzStreamEngine.importCbz(file, bookDir, id, storageMode = effectiveMode, sourceUri = sourceUri)
                isMobi -> MobiStreamEngine.importMobi(file, bookDir, id, storageMode = effectiveMode, sourceUri = sourceUri)
                isPdf -> PdfStreamEngine.importPdf(file, bookDir, id, storageMode = effectiveMode, sourceUri = sourceUri)
                isEpub -> EpubStreamEngine.importEpub(file, bookDir, id, storageMode = effectiveMode, sourceUri = sourceUri)
                else -> TxtStreamEngine.importTxt(file, bookDir, id, storageMode = effectiveMode, sourceUri = sourceUri)
            }
            cleanupRedundantBookFiles(bookDir)
            entry
        } catch (_: Throwable) {
            try {
                bookDir.deleteRecursively()
            } catch (_: Throwable) {
            }
            null
        }
    }

    fun importBookFromUri(
        repo: BookRepository,
        uri: Uri,
        displayName: String = "",
        storageMode: BookStorageMode = BookStorageMode.LINKED_URI,
    ): BookEntry? {
        val resolver = repo.context.contentResolver
        val resolvedName = displayName.trim().ifEmpty { queryDisplayNameForUri(repo, uri) ?: "book" }
        val lowerName = resolvedName.lowercase()
        val mime = runCatching { resolver.getType(uri)?.lowercase().orEmpty() }.getOrDefault("")
        val isCbz = lowerName.endsWith(".cbz") || mime.contains("comicbook+zip") || mime.contains("x-cbz")
        val isMobi = !isCbz && (lowerName.endsWith(".mobi") || lowerName.endsWith(".prc") || lowerName.endsWith(".azw") ||
            mime.contains("mobipocket") ||
            (!lowerName.endsWith(".epub") && !lowerName.endsWith(".pdf") && !lowerName.endsWith(".txt") && MobiStreamEngine.hasMobiMagicUri(resolver, uri)))
        val isPdf = !isCbz && !isMobi && (lowerName.endsWith(".pdf") ||
            mime.contains("pdf") ||
            (!lowerName.endsWith(".epub") && !lowerName.endsWith(".txt") && PdfStreamEngine.hasPdfMagicUri(resolver, uri)))
        val isEpub = !isCbz && !isMobi && !isPdf && (
            lowerName.endsWith(".epub") ||
                mime.contains("epub") ||
                (!lowerName.endsWith(".txt") && hasZipMagicUri(repo, uri))
            )
        val isTxt = !isCbz && !isMobi && !isPdf && !isEpub && (lowerName.endsWith(".txt") || mime.startsWith("text/"))
        if (!isEpub && !isTxt && !isPdf && !isCbz && !isMobi) return null

        val id = BookRepository.newBookId()
        val bookDir = File(repo.booksRootDir, id).apply { mkdirs() }
        return try {
            val entry = when {
                isCbz -> CbzStreamEngine.importCbzFromUri(
                    uri = uri,
                    displayName = resolvedName,
                    bookDir = bookDir,
                    id = id,
                    storageMode = storageMode,
                    contentResolver = resolver,
                )
                isMobi -> MobiStreamEngine.importMobiFromUri(
                    uri = uri,
                    displayName = resolvedName,
                    bookDir = bookDir,
                    id = id,
                    storageMode = storageMode,
                    contentResolver = resolver,
                )
                isPdf -> PdfStreamEngine.importPdfFromUri(
                    uri = uri,
                    displayName = resolvedName,
                    bookDir = bookDir,
                    id = id,
                    storageMode = storageMode,
                    contentResolver = resolver,
                )
                isEpub -> EpubStreamEngine.importEpubFromUri(
                    uri = uri,
                    displayName = resolvedName,
                    bookDir = bookDir,
                    id = id,
                    storageMode = storageMode,
                    contentResolver = resolver,
                )
                else -> TxtStreamEngine.importTxtFromUri(
                    uri = uri,
                    displayName = resolvedName,
                    bookDir = bookDir,
                    id = id,
                    storageMode = storageMode,
                    contentResolver = resolver,
                )
            }
            cleanupRedundantBookFiles(bookDir)
            entry
        } catch (_: Throwable) {
            runCatching { bookDir.deleteRecursively() }
            null
        }
    }

    fun importBookSource(
        repo: BookRepository,
        sourcePathOrUri: String,
        storageMode: BookStorageMode = BookStorageMode.MANAGED_COPY,
        sourceUri: String? = null,
        displayName: String? = null,
    ): BookEntry? {
        val trimmed = sourcePathOrUri.trim()
        if (AppContentResolverHolder.isContentUri(trimmed)) {
            return importBookFromUri(
                repo = repo,
                uri = Uri.parse(trimmed),
                displayName = displayName.orEmpty(),
                storageMode = storageMode,
            )
        }
        return importBookFile(
            repo = repo,
            file = File(trimmed),
            storageMode = storageMode,
            sourceUri = sourceUri,
        )
    }

    fun saveCustomCover(repo: BookRepository, bookDir: String, coverFile: File): String? {
        if (!coverFile.exists() || !coverFile.isFile || coverFile.length() <= 0L) return null
        return try {
            val isSharedCustomDir = bookDir.isBlank()
            val dir = if (!isSharedCustomDir) {
                File(bookDir).apply { mkdirs() }
            } else {
                File(repo.booksRootDir, "custom_covers").apply { mkdirs() }
            }
            val ext = coverFile.extension.lowercase().takeIf {
                it == "jpg" || it == "jpeg" || it == "png" || it == "webp"
            } ?: "jpg"
            val target = File(dir, "custom_cover_${System.currentTimeMillis()}.$ext")
            val srcCanon = runCatching { coverFile.canonicalPath }.getOrNull()
            val targetCanon = runCatching { target.canonicalPath }.getOrNull()
            if (srcCanon == null || srcCanon != targetCanon) {
                val tmp = File(dir, "${target.name}.tmp")
                coverFile.copyTo(tmp, overwrite = true)
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
            if (target.exists() && target.length() > 0L) {
                if (!isSharedCustomDir) {
                    dir.listFiles()?.forEach { f ->
                        if (f.isFile && f.absolutePath != target.absolutePath) {
                            val lower = f.name.lowercase()
                            val removeOld = lower.startsWith("custom_cover") ||
                                lower == "cover.jpg" ||
                                lower == "cover.jpeg" ||
                                lower == "cover.png" ||
                                lower == "cover.webp"
                            if (removeOld) {
                                try {
                                    f.delete()
                                } catch (_: Throwable) {
                                }
                            }
                        }
                    }
                }
                target.absolutePath
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun importFontFile(repo: BookRepository, file: File): ImportedFont? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val ext = file.extension.lowercase()
        if (ext != "ttf" && ext != "otf") return null
        return try {
            val dir = repo.fontsRootDir
            val rawName = file.nameWithoutExtension.trim().ifEmpty { "自定义字体" }
            val safeName = sanitizeFileName(rawName)
            val target = File(dir, "$safeName.$ext")
            if (file.canonicalPath != target.canonicalPath) {
                file.copyTo(target, overwrite = true)
            }
            if (isTransientPickerCacheFile(repo, file) && file.canonicalPath != target.canonicalPath) {
                runCatching { file.delete() }
            }
            ImportedFont(name = rawName, path = target.absolutePath)
        } catch (_: Throwable) {
            null
        }
    }

    fun deleteFontFile(font: ImportedFont) {
        if (font.path.isBlank()) return
        try {
            val target = File(font.path)
            if (target.isFile) {
                target.delete()
            } else if (target.isDirectory) {
                val parentName = target.parentFile?.name
                if (parentName == "fonts" || parentName == "ui_fonts") {
                    target.deleteRecursively()
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun evictLocalBookFilesKeepingCover(repo: BookRepository, book: BookEntry): Boolean {
        if (book.bookDir.isBlank()) return false
        return try {
            val dir = File(book.bookDir)
            if (!dir.exists() || !dir.isDirectory || dir.name == "custom_covers") return false
            val dirCanon = dir.canonicalPath
            val allowedRoots = candidateBooksRoots(repo).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
            val underAllowedRoot = allowedRoots.any { root ->
                dirCanon.startsWith(root + File.separator) && dirCanon != root
            }
            if (!underAllowedRoot) return false
            val coverCanon = book.coverPath?.takeIf { it.isNotBlank() }?.let {
                runCatching { File(it).canonicalPath }.getOrNull()
            }
            var freedAny = false
            dir.listFiles()?.forEach { child ->
                val lower = child.name.lowercase()
                val childCanon = runCatching { child.canonicalPath }.getOrNull()
                val keepFile = (coverCanon != null && childCanon == coverCanon) ||
                    lower.startsWith("cover") ||
                    lower.startsWith("custom_cover") ||
                    lower.startsWith("cloud_cover") ||
                    lower == BookRepository.ANNOTATIONS_FILE_NAME.lowercase() ||
                    lower == BookRepository.CHARACTERS_FILE_NAME.lowercase() ||
                    lower == BookRepository.COLOR_SEMANTICS_FILE_NAME.lowercase()
                if (!keepFile) {
                    if (child.deleteRecursively()) {
                        freedAny = true
                    }
                }
            }
            freedAny
        } catch (_: Throwable) {
            false
        }
    }

    fun deleteBookFiles(repo: BookRepository, book: BookEntry) {
        if (book.bookDir.isBlank()) return
        try {
            val dir = File(book.bookDir)
            if (!dir.exists() || dir.name == "custom_covers") return
            val dirCanon = dir.canonicalPath
            val allowedRoots = candidateBooksRoots(repo).mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
            val underAllowedRoot = allowedRoots.any { root ->
                dirCanon.startsWith(root + File.separator) && dirCanon != root
            }
            if (underAllowedRoot) {
                dir.deleteRecursively()
            }
        } catch (_: Throwable) {
        }
    }

    fun countManagedCopiesOnDisk(
        repo: BookRepository,
        books: List<BookEntry>? = null,
    ): Pair<Int, Long> {
        val resolvedBooks = books ?: repo.loadBooksFast()
        var count = 0
        var totalBytes = 0L
        val seenFiles = HashSet<String>(resolvedBooks.size)
        for (book in resolvedBooks) {
            if (book.format == BookFormat.webComic || book.format == BookFormat.webNovel) continue
            if (book.bookDir.isBlank()) continue
            val localName = book.format.managedFileName()
            val localCopy = File(book.bookDir, localName)
            if (localCopy.exists() && localCopy.isFile) {
                val len = localCopy.length().coerceAtLeast(0L)
                if (len > 0L) {
                    val canon = runCatching { localCopy.canonicalPath }.getOrElse { localCopy.absolutePath }
                    if (seenFiles.add(canon)) {
                        count++
                        totalBytes += len
                    }
                }
            }
        }
        return count to totalBytes
    }

    fun calculateStorageStats(
        repo: BookRepository,
        books: List<BookEntry>? = null,
    ): StorageStats = calculateStorageStatsImpl(repo, books)

    internal const val PREF_STORAGE_BOOK_FILES = "squartor_cached_storage_book_files_v1"

    internal const val PREF_STORAGE_COVERS_FONTS = "squartor_cached_storage_covers_fonts_v1"

    internal const val PREF_STORAGE_CACHE = "squartor_cached_storage_cache_v1"

    internal const val PREF_STORAGE_METADATA = "squartor_cached_storage_metadata_v1"

    fun loadCachedStorageStats(
        repo: BookRepository,
        snapshot: Map<String, *>? = null,
    ): StorageStats? {
        val bookFiles = ((snapshot?.get(PREF_STORAGE_BOOK_FILES) as? Number)?.toLong()
            ?: repo.prefs.getLong(PREF_STORAGE_BOOK_FILES, -1L))
        val coversFonts = ((snapshot?.get(PREF_STORAGE_COVERS_FONTS) as? Number)?.toLong()
            ?: repo.prefs.getLong(PREF_STORAGE_COVERS_FONTS, -1L))
        val cache = ((snapshot?.get(PREF_STORAGE_CACHE) as? Number)?.toLong()
            ?: repo.prefs.getLong(PREF_STORAGE_CACHE, -1L))
        val metadata = ((snapshot?.get(PREF_STORAGE_METADATA) as? Number)?.toLong()
            ?: repo.prefs.getLong(PREF_STORAGE_METADATA, -1L))
        if (bookFiles < 0L && coversFonts < 0L && cache < 0L && metadata < 0L) return null
        val safeBookFiles = bookFiles.coerceAtLeast(0L)
        val safeCoversFonts = coversFonts.coerceAtLeast(0L)
        val safeCache = cache.coerceAtLeast(0L)
        val safeMetadata = metadata.coerceAtLeast(0L)
        return StorageStats(
            booksBytes = safeBookFiles + safeCoversFonts,
            cacheBytes = safeCache,
            bookFilesBytes = safeBookFiles,
            coversAndFontsBytes = safeCoversFonts,
            tempAndRenderCacheBytes = safeCache,
            metadataBytes = safeMetadata,
        )
    }

    fun clearCache(
        repo: BookRepository,
        validBooks: List<BookEntry>? = null,
        allowOrphanCleanup: Boolean = true,
        preservePickerCaches: Boolean = false,
    ) {
        EpubStreamEngine.clearCache()
        TxtStreamEngine.clearCache()
        PdfStreamEngine.clearCache()
        com.squartor.reader.novel.LegadoSourceRepository.clearCachesIfInitialized()

        listOfNotNull(
            repo.context.cacheDir,
            repo.context.externalCacheDir,
            runCatching { repo.context.codeCacheDir }.getOrNull(),
        ).forEach { cacheRoot ->
            try {
                cacheRoot.listFiles()?.forEach { child ->
                    if (preservePickerCaches && (child.name == "picked_books" || child.name == "picked_fonts")) {
                        return@forEach
                    }
                    try {
                        child.deleteRecursively()
                    } catch (_: Throwable) {
                    }
                }
            } catch (_: Throwable) {
            }
        }

        val (diskBooks, diskPrefValid) = runCatching { repo.loadBooksWithStatus() }.getOrElse { emptyList<BookEntry>() to false }
        val resolvedBooks = when {
            validBooks != null && validBooks.isNotEmpty() -> validBooks
            validBooks != null && validBooks.isEmpty() -> if (diskPrefValid && diskBooks.isEmpty()) emptyList() else null
            else -> if (diskPrefValid) diskBooks else null
        }
        val hasValidBookIndex = allowOrphanCleanup && resolvedBooks != null
        val validBookIds = resolvedBooks?.mapNotNull { it.id.takeIf(String::isNotBlank) }?.toSet() ?: emptySet()
        val referencedPaths = HashSet<String>()
        val referencedBookDirs = HashSet<String>()
        if (resolvedBooks != null) {
            for (b in resolvedBooks) {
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
        }

        for (booksDir in candidateBooksRoots(repo)) {
            if (booksDir.exists() && booksDir.isDirectory) {
                booksDir.listFiles()?.filter { it.isDirectory }?.forEach { subDir ->
                    if (subDir.name == "custom_covers") return@forEach
                    val subCanon = runCatching { subDir.canonicalPath }.getOrElse { subDir.absolutePath }
                    val isReferenced = subDir.name in validBookIds || subCanon in referencedBookDirs
                    if (hasValidBookIndex && !isReferenced) {
                        runCatching { subDir.deleteRecursively() }
                    } else {
                        cleanupRedundantBookFiles(subDir)
                    }
                }
            }
        }

        val flutterDocDir = File(repo.context.dataDir, "app_flutter")
        if (flutterDocDir.exists()) {
            for (legacyName in listOf("flutter_assets", "picked_books", "open_books", "epub", "temp_books")) {
                val legacyDir = File(flutterDocDir, legacyName)
                if (legacyDir.exists()) {
                    deleteUnreferencedFilesUnder(legacyDir, referencedPaths)
                }
            }
            if (hasValidBookIndex) {
                val legacyBooksDir = File(flutterDocDir, "books")
                if (legacyBooksDir.exists()) {
                    deleteUnreferencedFilesUnder(legacyBooksDir, referencedPaths)
                }
            }
        }
    }

    fun cleanupTransientPickerCaches(
        repo: BookRepository,
        maxAgeMillis: Long = 10 * 60 * 1000L,
    ) {
        val now = System.currentTimeMillis()
        for (cacheRoot in listOfNotNull(repo.context.cacheDir, repo.context.externalCacheDir)) {
            for (subName in listOf("picked_fonts", "picked_books")) {
                val tempDir = File(cacheRoot, subName)
                if (tempDir.exists() && tempDir.isDirectory) {
                    tempDir.listFiles()?.forEach { child ->
                        if (now - child.lastModified() >= maxAgeMillis) {
                            runCatching { child.deleteRecursively() }
                        }
                    }
                }
            }
        }
    }

    fun finalizeStorageMigrationV2(repo: BookRepository, oldCoversToDelete: List<File>) {
        for (oldCover in oldCoversToDelete) {
            runCatching { oldCover.delete() }
        }
        repo.prefs.edit().putBoolean(BookRepository.KEY_STORAGE_MIGRATION_V2_DONE, true).commit()
    }

    fun runStorageMigrationV2IfNeeded(
        repo: BookRepository,
        books: List<BookEntry>,
        commitInPlace: Boolean = true,
    ): StorageMigrationResult = runStorageMigrationV2IfNeededImpl(repo, books, commitInPlace)

    fun commitReclaimedCopiesAndDeleteFiles(
        repo: BookRepository,
        booksToSave: List<BookEntry>,
        localCopiesToDelete: List<File>,
    ): Boolean {
        if (!repo.saveBooksSync(booksToSave)) {
            return false
        }
        for (copyFile in localCopiesToDelete) {
            runCatching { copyFile.delete() }
        }
        return true
    }

    fun reclaimRedundantManagedCopies(
        repo: BookRepository,
        books: List<BookEntry>,
        commitInPlace: Boolean = true,
    ): ReclaimManagedCopiesResult {
        var reclaimedBookCount = 0
        var reclaimedBytes = 0L
        val filesToDeleteAfterSave = mutableListOf<File>()

        val updatedBooks = books.map { book ->
            if (book.bookDir.isBlank()) {
                return@map book
            }
            val localFileName = book.format.managedFileName()
            val localCopy = File(book.bookDir, localFileName)
            if (!localCopy.exists() || !localCopy.isFile || localCopy.length() <= 0L) {
                return@map book
            }

            val localLen = localCopy.length()

            // 1. Check direct readable local external file first
            val externalCandidate = findMatchingExternalFile(repo, book, localCopy)
            if (externalCandidate != null && externalCandidate.length() == localLen) {
                val sameContent = runCatching {
                    sha256Hex(externalCandidate) == sha256Hex(localCopy)
                }.getOrDefault(false)
                if (sameContent) {
                    filesToDeleteAfterSave.add(localCopy)
                    reclaimedBookCount++
                    reclaimedBytes += localLen
                    return@map relinkBookToExternalFile(book, externalCandidate, localLen)
                }
            }

            // 2. On Android 11+ Scoped Storage, check persisted SAF content:// sourceUri
            val uriStr = book.sourceUri?.trim()?.takeIf { AppContentResolverHolder.isContentUri(it) }
            if (uriStr != null) {
                val uri = Uri.parse(uriStr)
                val uriLen = queryContentUriSize(repo, uri)
                if ((uriLen <= 0L || uriLen == localLen) && canOpenSafBook(repo, uri, book.format)) {
                    val sameContent = runCatching {
                        sha256HexUri(repo, uri) == sha256Hex(localCopy)
                    }.getOrDefault(false)
                    if (sameContent) {
                        filesToDeleteAfterSave.add(localCopy)
                        reclaimedBookCount++
                        reclaimedBytes += localLen
                        return@map relinkBookToSafUri(book, uriStr, localLen)
                    }
                }
            }

            book
        }

        if (reclaimedBookCount > 0 && commitInPlace) {
            commitReclaimedCopiesAndDeleteFiles(repo, updatedBooks, filesToDeleteAfterSave)
        }
        return ReclaimManagedCopiesResult(
            updatedBooks = updatedBooks,
            reclaimedBookCount = reclaimedBookCount,
            reclaimedBytes = reclaimedBytes,
            localCopiesToDelete = filesToDeleteAfterSave,
        )
    }

    fun relinkManagedCopiesFromSafTree(
        repo: BookRepository,
        books: List<BookEntry>,
        treeUri: Uri,
        onProgress: (String) -> Unit = {},
    ): RelinkSafTreeResult {
        onProgress("正在扫描所选文件夹…")
        val candidates = collectSafTreeBookCandidates(repo, treeUri)
        return relinkManagedCopiesFromCandidates(
            repo = repo,
            books = books,
            candidates = candidates,
            onProgress = onProgress,
        )
    }

    /**
     * 一键全自动释放应用内书籍空间（静读天下 / ReadEra 同款机制）：
     * 1. 全盘高速按文件大小 + SHA-256 查找手机里已有的原书，找到则直接原地改读原文件（不移动）；
     * 2. 找不到的（如 QQ / 微信直接打开导入、或原文件已被删），自动安全移至 `Documents/SQuartor/`
     *    并改读该公开路径，彻底腾空应用内空间且 100% 保留进度与笔记。
     */

    fun autoReleaseManagedCopiesAllFiles(
        repo: BookRepository,
        books: List<BookEntry>,
        searchRoot: File,
        publicOutputDir: File,
        onProgress: (String) -> Unit = {},
    ): AutoReleaseManagedResult = autoReleaseManagedCopiesAllFilesImpl(repo, books, searchRoot, publicOutputDir, onProgress)

    fun relinkBookToSafUri(
        book: BookEntry,
        safUri: String,
        fileSizeBytes: Long,
        sourceSha256: String? = book.sourceSha256,
    ): BookEntry {
        val updatedChapters = book.chapters.mapIndexed { idx, ch ->
            val fp = ch.filePath.trim()
            val nextFilePath = when {
                fp.startsWith("sq-epub://") -> {
                    val fragment = fp.substringAfter('#', ch.href)
                    "sq-epub://$safUri#$fragment"
                }
                fp.startsWith("sq-txt://") -> {
                    val fragment = fp.substringAfter('#', idx.toString())
                    "sq-txt://$safUri#$fragment"
                }
                fp.startsWith("sq-pdf://") -> {
                    val fragment = fp.substringAfterLast('#', idx.toString())
                    "sq-pdf://$safUri#$fragment"
                }
                fp.startsWith("sq-cbz://") -> {
                    CbzStreamEngine.buildCbzImageUri(safUri, ch.href)
                }
                fp.startsWith("sq-mobi://") -> {
                    val fragment = fp.substringAfterLast('#', idx.toString())
                    "sq-mobi://$safUri#$fragment"
                }
                book.format == BookFormat.epub -> "sq-epub://$safUri#${ch.href}"
                book.format == BookFormat.pdf -> "sq-pdf://$safUri#$idx"
                book.format == BookFormat.cbz -> CbzStreamEngine.buildCbzImageUri(safUri, ch.href)
                book.format == BookFormat.mobi -> "sq-mobi://$safUri#$idx"
                else -> "sq-txt://$safUri#$idx"
            }
            ch.copy(filePath = nextFilePath)
        }
        return book.copy(
            sourcePath = safUri,
            sourceUri = safUri,
            storageMode = BookStorageMode.LINKED_URI,
            fileSizeBytes = fileSizeBytes,
            sourceSha256 = sourceSha256 ?: book.sourceSha256,
            chapters = updatedChapters,
        )
    }

    fun relinkBookToExternalFile(
        book: BookEntry,
        externalFile: File,
        fileSizeBytes: Long = externalFile.length().coerceAtLeast(0L),
        sourceSha256: String? = book.sourceSha256,
    ): BookEntry {
        val extAbs = externalFile.absolutePath
        val updatedChapters = book.chapters.mapIndexed { idx, ch ->
            val fp = ch.filePath.trim()
            val nextFilePath = when {
                fp.startsWith("sq-epub://") -> {
                    val fragment = fp.substringAfter('#', ch.href)
                    "sq-epub://$extAbs#$fragment"
                }
                fp.startsWith("sq-txt://") -> {
                    val fragment = fp.substringAfter('#', idx.toString())
                    "sq-txt://$extAbs#$fragment"
                }
                fp.startsWith("sq-pdf://") -> {
                    val fragment = fp.substringAfterLast('#', idx.toString())
                    "sq-pdf://$extAbs#$fragment"
                }
                fp.startsWith("sq-cbz://") -> {
                    CbzStreamEngine.buildCbzImageUri(extAbs, ch.href)
                }
                fp.startsWith("sq-mobi://") -> {
                    val fragment = fp.substringAfterLast('#', idx.toString())
                    "sq-mobi://$extAbs#$fragment"
                }
                book.format == BookFormat.epub -> "sq-epub://$extAbs#${ch.href}"
                book.format == BookFormat.pdf -> "sq-pdf://$extAbs#$idx"
                book.format == BookFormat.cbz -> CbzStreamEngine.buildCbzImageUri(extAbs, ch.href)
                book.format == BookFormat.mobi -> "sq-mobi://$extAbs#$idx"
                else -> "sq-txt://$extAbs#$idx"
            }
            ch.copy(filePath = nextFilePath)
        }
        return book.copy(
            sourcePath = extAbs,
            sourceUri = null,
            storageMode = BookStorageMode.LINKED_URI,
            fileSizeBytes = fileSizeBytes,
            sourceSha256 = sourceSha256 ?: book.sourceSha256,
            chapters = updatedChapters,
        )
    }

    fun isBookSourceAccessible(
        repo: BookRepository,
        book: BookEntry,
    ): Boolean {
        if (book.format == BookFormat.webComic ||
            book.remoteComicMeta != null ||
            book.format == BookFormat.webNovel ||
            book.remoteNovelMeta != null
        ) {
            return true
        }
        val src = book.sourcePath.trim()
        if (src.isNotEmpty()) {
            val readable = if (AppContentResolverHolder.isContentUri(src)) {
                canReadContentUri(repo, src)
            } else {
                val f = File(src)
                f.exists() && f.isFile && f.canRead() && f.length() > 0L
            }
            if (readable) return true
        }
        val uriFallback = book.sourceUri?.trim().orEmpty()
        if (uriFallback.isNotEmpty() && uriFallback != src && AppContentResolverHolder.isContentUri(uriFallback)) {
            if (canReadContentUri(repo, uriFallback)) return true
        }
        if (book.bookDir.isNotBlank()) {
            val localCopy = File(book.bookDir, book.format.managedFileName())
            if (localCopy.exists() && localCopy.isFile && localCopy.canRead() && localCopy.length() > 0L) {
                return true
            }
        }
        return false
    }

    fun computeBookSourceSha256(
        repo: BookRepository,
        book: BookEntry,
    ): String? {
        val src = book.sourcePath.trim()
        if (src.isNotEmpty()) {
            val digest = if (AppContentResolverHolder.isContentUri(src)) {
                runCatching { sha256HexUri(repo, Uri.parse(src)) }.getOrNull()
            } else {
                val f = File(src)
                if (f.exists() && f.isFile && f.canRead() && f.length() > 0L) {
                    runCatching { sha256Hex(f) }.getOrNull()
                } else {
                    null
                }
            }
            if (!digest.isNullOrBlank()) return digest
        }
        val uriFallback = book.sourceUri?.trim().orEmpty()
        if (uriFallback.isNotEmpty() && uriFallback != src && AppContentResolverHolder.isContentUri(uriFallback)) {
            val digest = runCatching { sha256HexUri(repo, Uri.parse(uriFallback)) }.getOrNull()
            if (!digest.isNullOrBlank()) return digest
        }
        if (book.bookDir.isNotBlank()) {
            val localCopy = File(book.bookDir, book.format.managedFileName())
            if (localCopy.exists() && localCopy.isFile && localCopy.canRead() && localCopy.length() > 0L) {
                return runCatching { sha256Hex(localCopy) }.getOrNull()
            }
        }
        return null
    }

    /**
     * 尝试自动找回被用户移动或重命名的「引用原文件」书籍：
     * 1. 先检查应用内是否有托管副本或原路径已恢复；
     * 2. 无需额外权限：扫描系统已持久授权的 SAF 书库目录；
     * 3. 若传入可读的 [searchRoot]（已授予所有文件访问权限）：全盘高速按大小 + SHA-256（旧书无指纹则按大小 + 文件名或唯一大小+格式）查找。
     */

    fun locateMovedBookSource(
        repo: BookRepository,
        book: BookEntry,
        searchRoot: File? = null,
    ): BookEntry? = locateMovedBookSourceImpl(repo, book, searchRoot)

    fun relinkMovedBookToUri(
        repo: BookRepository,
        book: BookEntry,
        uri: Uri,
        resolvedDirectFile: File? = null,
    ): BookEntry? {
        if (resolvedDirectFile != null && resolvedDirectFile.exists() && resolvedDirectFile.isFile && resolvedDirectFile.canRead() && resolvedDirectFile.length() > 0L) {
            val sha = runCatching { sha256Hex(resolvedDirectFile) }.getOrNull()
            return relinkBookToExternalFile(
                book = book,
                externalFile = resolvedDirectFile,
                fileSizeBytes = resolvedDirectFile.length(),
                sourceSha256 = sha,
            )
        }
        if (!canOpenSafBook(repo, uri, book.format)) return null
        val size = queryContentUriSize(repo, uri).takeIf { it > 0L } ?: book.fileSizeBytes
        val sha = runCatching { sha256HexUri(repo, uri) }.getOrNull()
        return relinkBookToSafUri(
            book = book,
            safUri = uri.toString(),
            fileSizeBytes = size,
            sourceSha256 = sha,
        )
    }

    fun repairBookPathsIfNeeded(
        repo: BookRepository,
        books: List<BookEntry>,
        persistIfChanged: Boolean = true,
    ): List<BookEntry> {
        var changed = false
        val result = books.map { book ->
            var current = book
            if (current.isCloudOnly) {
                if (current.bookDir.isNotBlank()) {
                    val bookDirFile = File(current.bookDir)
                    val coverMissing = current.coverPath.isNullOrBlank() || !File(current.coverPath).exists()
                    if (coverMissing) {
                        val cloudCover = File(bookDirFile, "cloud_cover.jpg").takeIf { it.exists() && it.length() > 0L }
                            ?: EpubStreamEngine.findExistingBookCover(bookDirFile)
                        if (cloudCover != null) {
                            current = current.copy(coverPath = cloudCover.absolutePath)
                            changed = true
                        }
                    }
                }
                return@map current
            }
            if (current.bookDir.isNotBlank()) {
                val bookDirFile = File(current.bookDir)
                val localFileName = current.format.managedFileName()
                val localCopy = File(bookDirFile, localFileName)
                val isContentSource = AppContentResolverHolder.isContentUri(current.sourcePath)
                val sourceMissing = when {
                    current.sourcePath.isBlank() -> true
                    isContentSource -> !canReadContentUri(repo, current.sourcePath)
                    else -> !File(current.sourcePath).exists()
                }
                if (sourceMissing && localCopy.exists()) {
                    current = current.copy(
                        sourcePath = localCopy.absolutePath,
                        storageMode = BookStorageMode.MANAGED_COPY,
                    )
                    changed = true
                }
                if (current.fileSizeBytes <= 0L && current.sourcePath.isNotBlank()) {
                    if (AppContentResolverHolder.isContentUri(current.sourcePath)) {
                        val uriLen = queryContentUriSize(repo, Uri.parse(current.sourcePath))
                        if (uriLen > 0L) {
                            current = current.copy(fileSizeBytes = uriLen)
                            changed = true
                        }
                    } else {
                        val srcFile = File(current.sourcePath)
                        if (srcFile.exists() && srcFile.isFile) {
                            current = current.copy(fileSizeBytes = srcFile.length().coerceAtLeast(0L))
                            changed = true
                        }
                    }
                }
                val coverMissing = current.coverPath.isNullOrBlank() || !File(current.coverPath).exists()
                if (coverMissing) {
                    val existingCover = EpubStreamEngine.findExistingBookCover(bookDirFile)?.absolutePath
                    if (existingCover != null) {
                        current = current.copy(coverPath = existingCover)
                        changed = true
                    } else if (current.format == BookFormat.epub &&
                        current.sourcePath.isNotBlank() &&
                        (AppContentResolverHolder.isContentUri(current.sourcePath) || File(current.sourcePath).exists())
                    ) {
                        val extracted = EpubStreamEngine.extractCoverIfMissing(
                            current.sourcePath,
                            bookDirFile,
                        )
                        if (extracted != null) {
                            current = current.copy(coverPath = extracted)
                            changed = true
                        }
                    }
                }
            }
            current
        }
        if (changed && persistIfChanged) {
            repo.saveBooks(result)
        }
        return result
    }
}
