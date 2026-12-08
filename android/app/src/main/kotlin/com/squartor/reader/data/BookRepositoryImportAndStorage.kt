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
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.StorageStats
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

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
            val file = File(font.path)
            if (file.exists() && file.isFile) {
                file.delete()
            }
        } catch (_: Throwable) {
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
                        nameLower == "book.epub" || nameLower == "book.txt" || nameLower == "book.pdf" -> {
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

    private const val PREF_STORAGE_BOOK_FILES = "squartor_cached_storage_book_files_v1"
    private const val PREF_STORAGE_COVERS_FONTS = "squartor_cached_storage_covers_fonts_v1"
    private const val PREF_STORAGE_CACHE = "squartor_cached_storage_cache_v1"
    private const val PREF_STORAGE_METADATA = "squartor_cached_storage_metadata_v1"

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

    private fun saveCachedStorageStats(repo: BookRepository, stats: StorageStats) {
        runCatching {
            repo.prefs.edit()
                .putLong(PREF_STORAGE_BOOK_FILES, stats.bookFilesBytes)
                .putLong(PREF_STORAGE_COVERS_FONTS, stats.coversAndFontsBytes)
                .putLong(PREF_STORAGE_CACHE, stats.tempAndRenderCacheBytes)
                .putLong(PREF_STORAGE_METADATA, stats.metadataBytes)
                .apply()
        }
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

    private fun inferBookFormatFromName(name: String): BookFormat? {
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

    private fun relinkManagedCopiesFromCandidates(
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

    private fun buildExpectedFileNamesForMovedBook(book: BookEntry): Set<String> {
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

    fun repairBookPathsIfNeeded(
        repo: BookRepository,
        books: List<BookEntry>,
        persistIfChanged: Boolean = true,
    ): List<BookEntry> {
        var changed = false
        val result = books.map { book ->
            var current = book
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

    private fun candidateBooksRoots(repo: BookRepository): List<File> {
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

    private fun candidateFontsRoots(repo: BookRepository): List<File> {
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

    private fun directoryFileBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        runCatching {
            dir.walkTopDown().forEach { f ->
                if (f.isFile) total += f.length().coerceAtLeast(0L)
            }
        }
        return total
    }

    private fun isCoverFileName(lowerName: String): Boolean =
        lowerName == "cover.jpg" ||
            lowerName == "cover.jpeg" ||
            lowerName == "cover.png" ||
            lowerName == "cover.webp" ||
            lowerName.startsWith("custom_cover")

    private fun deleteUnreferencedFilesUnder(dir: File, referencedPaths: Set<String>) {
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

    private fun isValidExternalBookFile(repo: BookRepository, candidate: File, localCopy: File): Boolean {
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

    private fun findMatchingExternalFile(repo: BookRepository, book: BookEntry, localCopy: File): File? {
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

    private fun resolveExternalFileFromUri(repo: BookRepository, uriString: String): File? {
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

    private fun sha256Hex(file: File): String {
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

    private fun sha256HexUri(repo: BookRepository, uri: Uri): String {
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

    private fun queryDisplayNameForUri(repo: BookRepository, uri: Uri): String? {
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

    private fun queryContentUriSize(repo: BookRepository, uri: Uri): Long {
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

    private fun hasZipMagicUri(repo: BookRepository, uri: Uri): Boolean {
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

    private fun canReadContentUri(repo: BookRepository, uriString: String): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            repo.context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                pfd.statSize != 0L
            } ?: false
        }.getOrDefault(false)
    }

    private fun canOpenSafBook(repo: BookRepository, uri: Uri, format: BookFormat): Boolean {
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

    private fun collectSafTreeBookCandidates(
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

    private fun walkSafTreeCursor(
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

    private fun walkDocumentFileTree(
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

    private fun cleanupRedundantBookFiles(bookDir: File) {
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

    private fun hasZipMagic(file: File): Boolean {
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

    private fun sanitizeFileName(input: String): String {
        return input.replace(Regex("""[\\/:*?"<>|]"""), "_")
    }
}
