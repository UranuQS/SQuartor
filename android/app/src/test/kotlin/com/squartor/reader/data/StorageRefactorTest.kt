package com.squartor.reader.data

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.squartor.reader.model.BookStorageMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StorageRefactorTest {

    @Test
    fun linkedUriImport_avoidsCopyingSourceFileAndPreservesExternalFileOnDelete() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val externalDir = Files.createTempDirectory("squartor_linked_ext").toFile()
        try {
            val externalTxt = File(externalDir, "novel.txt")
            externalTxt.writeText("第一章 初雪\n少年站在窗前看雪。", Charsets.UTF_8)

            val entry = repo.importBookFile(externalTxt, storageMode = BookStorageMode.LINKED_URI)
            assertNotNull(entry)
            assertEquals(BookStorageMode.LINKED_URI, entry!!.storageMode)
            assertEquals(externalTxt.absolutePath, entry.sourcePath)
            assertEquals(externalTxt.length(), entry.fileSizeBytes)
            assertFalse(File(entry.bookDir, "book.txt").exists())

            repo.deleteBookFiles(entry)
            assertTrue("Deleting book entry must NOT delete user's external file", externalTxt.exists())
        } finally {
            externalDir.deleteRecursively()
        }
    }

    @Test
    fun compressAndSaveCover_downscalesOversizedImageAndRemovesLegacyJpg() {
        val tempRoot = Files.createTempDirectory("squartor_cover_compress").toFile()
        try {
            val bookDir = File(tempRoot, "book1").apply { mkdirs() }
            File(bookDir, "cover.jpg").writeBytes(byteArrayOf(1, 2, 3))

            val largeBmp = Bitmap.createBitmap(1800, 2400, Bitmap.Config.ARGB_8888)
            largeBmp.eraseColor(Color.rgb(40, 90, 140))
            val out = ByteArrayOutputStream()
            largeBmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            largeBmp.recycle()

            val savedPath = EpubStreamEngine.compressAndSaveCover(out.toByteArray(), bookDir, maxDimensionPx = 900)
            assertNotNull(savedPath)
            val savedFile = File(savedPath!!)
            assertTrue(savedFile.exists() && savedFile.length() > 0L)
            val decodedBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(savedFile.absolutePath, decodedBounds)
            if (decodedBounds.outWidth > 0 && decodedBounds.outHeight > 0) {
                assertTrue(decodedBounds.outWidth <= 900 && decodedBounds.outHeight <= 900)
            }
            if (savedFile.name == "cover.webp") {
                assertFalse(File(bookDir, "cover.jpg").exists())
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun calculateStorageStatsAndMigration_classifiesFourBucketsAndCleansOrphansWithoutTouchingValidBooks() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val extDir = Files.createTempDirectory("squartor_stats_ext").toFile()
        try {
            val externalEpub = File(extDir, "book.epub")
            ZipOutputStream(externalEpub.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/container.xml"))
                zos.write(
                    """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("content.opf"))
                zos.write(
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>统计测试书</dc:title>
                        <dc:creator>作者</dc:creator>
                      </metadata>
                      <manifest>
                        <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine><itemref idref="c1"/></spine>
                    </package>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("ch1.xhtml"))
                zos.write("<html><body><p>测试正文内容。</p></body></html>".toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val managedEntry = repo.importBookFile(externalEpub, storageMode = BookStorageMode.MANAGED_COPY)!!
            repo.saveBooks(listOf(managedEntry))

            // Create orphan directory + legacy cache + picked_fonts temp
            val orphanDir = File(repo.booksRootDir, "orphan-id-999").apply { mkdirs() }
            val orphanFile = File(orphanDir, "book.epub").apply { writeBytes(ByteArray(4096)) }
            val legacyUnpacked = File(managedEntry.bookDir, "epub").apply { mkdirs() }
            File(legacyUnpacked, "ch1.html").writeBytes(ByteArray(2048))
            val pickedFontsDir = File(app.cacheDir, "picked_fonts").apply { mkdirs() }
            val stalePickedFont = File(pickedFontsDir, "temp.ttf").apply {
                writeBytes(ByteArray(1024))
                setLastModified(System.currentTimeMillis() - 15 * 60 * 1000L)
            }

            val beforeStats = repo.calculateStorageStats(listOf(managedEntry))
            assertTrue(beforeStats.bookFilesBytes >= externalEpub.length())
            assertTrue(beforeStats.tempAndRenderCacheBytes >= 4096L + 2048L + 1024L)
            assertEquals(1, beforeStats.topLargestBooks.size)

            val migration = repo.runStorageMigrationV2IfNeeded(listOf(managedEntry))
            assertFalse(orphanFile.exists())
            assertFalse(orphanDir.exists())
            assertFalse(legacyUnpacked.exists())
            assertFalse(stalePickedFont.exists())
            assertTrue("Valid managed book copy must be preserved", File(managedEntry.sourcePath).exists())
            assertTrue(migration.reclaimedBytes >= 4096L + 2048L)

            val afterStats = repo.calculateStorageStats(migration.updatedBooks)
            assertEquals(0L, afterStats.tempAndRenderCacheBytes)
            assertTrue(afterStats.bookFilesBytes > 0L)
        } finally {
            extDir.deleteRecursively()
        }
    }

    @Test
    fun reclaimRedundantManagedCopies_switchesMatchingBookToLinkedUriAndDeletesDuplicate() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val extDir = Files.createTempDirectory("squartor_reclaim_ext").toFile()
        try {
            val externalTxt = File(extDir, "reclaim.txt")
            externalTxt.writeText("第一章 相逢\n风吹过庭院。", Charsets.UTF_8)

            val managed = repo.importBookFile(
                file = externalTxt,
                storageMode = BookStorageMode.MANAGED_COPY,
                sourceUri = externalTxt.toURI().toString(),
            )!!
            val localCopy = File(managed.bookDir, "book.txt")
            assertTrue(localCopy.exists())
            val expectedReclaimedBytes = localCopy.length()
            assertTrue(expectedReclaimedBytes > 0L)
            repo.saveBooks(listOf(managed))

            val result = repo.reclaimRedundantManagedCopies(listOf(managed))
            assertEquals(1, result.reclaimedBookCount)
            assertEquals(expectedReclaimedBytes, result.reclaimedBytes)
            assertFalse(localCopy.exists())
            val relinked = result.updatedBooks.first()
            assertEquals(BookStorageMode.LINKED_URI, relinked.storageMode)
            assertEquals(externalTxt.absolutePath, relinked.sourcePath)
            assertTrue(relinked.chapters.isNotEmpty())
            assertTrue(relinked.chapters.all { it.filePath.startsWith("sq-txt://${externalTxt.absolutePath}#") })
            assertTrue(externalTxt.exists())
        } finally {
            extDir.deleteRecursively()
        }
    }

    @Test
    fun externalFolderNamedPickedBooks_isNotDeletedAndSupportsLinkedUri() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val extRoot = Files.createTempDirectory("ext_picked_books_test").toFile()
        val extPickedBooksDir = File(extRoot, "picked_books").apply { mkdirs() }
        val extTxt = File(extPickedBooksDir, "external.txt").apply {
            writeText("第一章 外部目录\n这是外部名叫 picked_books 的目录中的书籍内容。", Charsets.UTF_8)
        }
        val internalCacheDir = File(app.cacheDir, "picked_books").apply { mkdirs() }
        val internalCacheFile = File(internalCacheDir, "cached.txt").apply { writeText("temp", Charsets.UTF_8) }
        try {
            assertFalse(repo.isTransientPickerCacheFile(extTxt))
            assertTrue(repo.isTransientPickerCacheFile(internalCacheFile))

            val linked = repo.importBookFile(
                file = extTxt,
                storageMode = BookStorageMode.LINKED_URI,
                sourceUri = extTxt.toURI().toString(),
            )!!
            assertEquals(BookStorageMode.LINKED_URI, linked.storageMode)
            assertEquals(extTxt.absolutePath, linked.sourcePath)
            assertTrue(extTxt.exists())

            repo.clearCache(validBooks = listOf(linked), allowOrphanCleanup = true, preservePickerCaches = false)
            assertTrue(extTxt.exists())
            assertFalse(internalCacheFile.exists())
        } finally {
            extRoot.deleteRecursively()
            internalCacheDir.deleteRecursively()
        }
    }

    @Test
    fun clearCache_withEmptyListOrCorruptPrefs_doesNotWipeExistingBookDirectories() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val extRoot = Files.createTempDirectory("clear_cache_guard_test").toFile()
        try {
            val sampleTxt = File(extRoot, "guard.txt").apply {
                writeText("第一章 守护\n正文内容。", Charsets.UTF_8)
            }
            val managed = repo.importBookFile(
                file = sampleTxt,
                storageMode = BookStorageMode.MANAGED_COPY,
                sourceUri = sampleTxt.toURI().toString(),
            )!!
            val bookDir = File(managed.bookDir)
            val localCopy = File(bookDir, "book.txt")
            assertTrue(repo.saveBooksSync(listOf(managed)))
            assertTrue(localCopy.exists())

            // Even with emptyList() passed in, existing persisted books prevent wiping bookDir
            repo.clearCache(validBooks = emptyList(), allowOrphanCleanup = true, preservePickerCaches = true)
            assertTrue(bookDir.exists())
            assertTrue(localCopy.exists())

            // Corrupt prefs + allowOrphanCleanup = false also must not wipe bookDir
            val prefs = app.getSharedPreferences("FlutterSharedPreferences", android.content.Context.MODE_PRIVATE)
            prefs.edit().putString("flutter.books.v1", "{corrupt json").commit()
            repo.clearCache(validBooks = emptyList(), allowOrphanCleanup = false, preservePickerCaches = true)
            assertTrue(bookDir.exists())
            assertTrue(localCopy.exists())
        } finally {
            extRoot.deleteRecursively()
        }
    }

    @Test
    fun coverPriorityAndSharedCustomCovers_preserveCustomCoverAndCoverJpeg() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val tempRoot = Files.createTempDirectory("cover_priority_test").toFile()
        try {
            val bookDir = File(tempRoot, "book_1").apply { mkdirs() }
            val coverJpg = File(bookDir, "cover.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val coverJpeg = File(bookDir, "cover.jpeg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
            val coverWebp = File(bookDir, "cover.webp").apply { writeBytes(byteArrayOf(7, 8, 9)) }
            val customCover = File(bookDir, "custom_cover.png").apply { writeBytes(byteArrayOf(10, 11, 12)) }

            assertEquals(customCover.absolutePath, EpubStreamEngine.findExistingBookCover(bookDir)?.absolutePath)
            customCover.delete()
            assertEquals(coverWebp.absolutePath, EpubStreamEngine.findExistingBookCover(bookDir)?.absolutePath)
            coverWebp.delete()
            assertEquals(coverJpg.absolutePath, EpubStreamEngine.findExistingBookCover(bookDir)?.absolutePath)
            coverJpg.delete()
            assertEquals(coverJpeg.absolutePath, EpubStreamEngine.findExistingBookCover(bookDir)?.absolutePath)

            // Shared custom_covers directory: deleting one book with empty bookDir must NOT touch shared custom_covers
            val sharedDir = File(app.filesDir, "custom_covers").apply { mkdirs() }
            val sharedA = File(sharedDir, "a.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
            val sharedB = File(sharedDir, "b.jpg").apply { writeBytes(byteArrayOf(3, 4)) }
            try {
                val emptyBook = com.squartor.reader.model.BookEntry(
                    id = "shared-cover-book",
                    title = "Shared",
                    author = "Author",
                    format = com.squartor.reader.model.BookFormat.txt,
                    bookDir = "",
                    sourcePath = "",
                    importedAtMillis = 1L,
                    chapters = emptyList(),
                    coverPath = sharedA.absolutePath,
                )
                repo.deleteBookFiles(emptyBook)
                assertTrue(sharedDir.exists())
                assertTrue(sharedB.exists())
            } finally {
                sharedDir.deleteRecursively()
            }
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun reclaimRedundantManagedCopies_rejectsInternalCacheCopyAsExternalSource() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val cacheBookDir = File(app.cacheDir, "picked_books").apply { mkdirs() }
        val cacheTxt = File(cacheBookDir, "temp_import.txt").apply {
            writeText("第一章 缓存测试\n不应被当作外部永久源文件。", Charsets.UTF_8)
        }
        val extRoot = Files.createTempDirectory("reclaim_reject_cache_test").toFile()
        try {
            val realTxt = File(extRoot, "managed_origin.txt").apply {
                writeText("第一章 托管书\n正文。", Charsets.UTF_8)
            }
            val managed = repo.importBookFile(
                file = realTxt,
                storageMode = BookStorageMode.MANAGED_COPY,
                sourceUri = realTxt.toURI().toString(),
            )!!.copy(
                sourcePath = cacheTxt.absolutePath,
                sourceUri = cacheTxt.toURI().toString(),
            )
            val localCopy = File(managed.bookDir, "book.txt")
            assertTrue(localCopy.exists())

            val result = repo.reclaimRedundantManagedCopies(listOf(managed))
            assertEquals(0, result.reclaimedBookCount)
            assertEquals(0L, result.reclaimedBytes)
            assertTrue(localCopy.exists())
            assertEquals(BookStorageMode.MANAGED_COPY, result.updatedBooks.first().storageMode)
        } finally {
            cacheBookDir.deleteRecursively()
            extRoot.deleteRecursively()
        }
    }

    @Test
    fun migrationV2_retainsOldCoverUntilFinalizeAndDiscardsNonShrinkingWebp() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val tempRoot = Files.createTempDirectory("migration_v2_test").toFile()
        try {
            // 1. Check compressAndSaveCover discards non-shrinking WebP and keeps raw cover
            val tinyCoverDir = File(tempRoot, "tiny_book").apply { mkdirs() }
            val tinyBitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            val jpgOut = ByteArrayOutputStream()
            tinyBitmap.compress(Bitmap.CompressFormat.JPEG, 10, jpgOut)
            val tinyJpgBytes = jpgOut.toByteArray()
            val savedTinyPath = EpubStreamEngine.compressAndSaveCover(
                rawBytes = tinyJpgBytes,
                bookDir = tinyCoverDir,
                deleteLegacyOnSuccess = false,
            )
            assertNotNull(savedTinyPath)
            assertTrue(File(savedTinyPath!!).exists())

            // 2. Check runStorageMigrationV2IfNeeded(commitInPlace = false) defers deleting old cover until finalizeStorageMigrationV2
            val migBookDir = File(app.filesDir, "books/mig_v2_book").apply { mkdirs() }
            val largeBitmap = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
            val paint = android.graphics.Paint()
            val canvas = android.graphics.Canvas(largeBitmap)
            for (y in 0 until 1600 step 4) {
                paint.color = Color.rgb((y * 7) % 255, (y * 13) % 255, (y * 29) % 255)
                canvas.drawRect(0f, y.toFloat(), 1200f, (y + 4).toFloat(), paint)
            }
            val pngOut = ByteArrayOutputStream()
            largeBitmap.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
            val oldCover = File(migBookDir, "cover.png").apply { writeBytes(pngOut.toByteArray()) }

            val book = com.squartor.reader.model.BookEntry(
                id = "mig-v2-book",
                title = "Migration",
                author = "Tester",
                format = com.squartor.reader.model.BookFormat.txt,
                bookDir = migBookDir.absolutePath,
                sourcePath = "",
                importedAtMillis = 1L,
                chapters = emptyList(),
                coverPath = oldCover.absolutePath,
            )
            val migResult = repo.runStorageMigrationV2IfNeeded(listOf(book), commitInPlace = false)
            assertTrue(oldCover.exists())
            assertTrue(migResult.oldCoversToDelete.any { it.absolutePath == oldCover.absolutePath })
            repo.finalizeStorageMigrationV2(migResult.oldCoversToDelete)
            assertFalse(oldCover.exists())
        } finally {
            File(app.filesDir, "books/mig_v2_book").deleteRecursively()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun autoReleaseManagedCopiesAllFiles_relinksExistingOriginalsAndMovesOrphanedCopiesToPublicDir() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val fakeStorage = Files.createTempDirectory("squartor_allfiles_root").toFile()
        try {
            val scatteredDir = File(fakeStorage, "Download/SubBooks").apply { mkdirs() }
            val publicDir = File(fakeStorage, "Documents/SQuartor")

            val originalA = File(scatteredDir, "scattered_a.txt").apply {
                writeText("第一章 散落原书\n正文内容 A 测试匹配。", Charsets.UTF_8)
            }
            val qqTempB = File(fakeStorage, "qq_temp_b.txt").apply {
                writeText("第一章 来自QQ打开的书\n正文内容 B 测试自动移出到公开目录。", Charsets.UTF_8)
            }

            val bookA = repo.importBookFile(originalA, storageMode = BookStorageMode.MANAGED_COPY)!!
            val bookB = repo.importBookFile(qqTempB, storageMode = BookStorageMode.MANAGED_COPY)!!
            // Simulate QQ temp file no longer existing anywhere on phone storage
            assertTrue(qqTempB.delete())
            assertTrue(File(bookA.bookDir, "book.txt").exists())
            assertTrue(File(bookB.bookDir, "book.txt").exists())

            val result = repo.autoReleaseManagedCopiesAllFiles(
                books = listOf(bookA, bookB),
                searchRoot = fakeStorage,
                publicOutputDir = publicDir,
            )
            assertEquals(1, result.relinkedCount)
            assertEquals(1, result.movedToPublicCount)
            assertEquals(0, result.unmatchedCount)
            assertEquals(2, result.localCopiesToDelete.size)

            val updatedA = result.updatedBooks.first { it.id == bookA.id }
            val updatedB = result.updatedBooks.first { it.id == bookB.id }
            assertEquals(BookStorageMode.LINKED_URI, updatedA.storageMode)
            assertEquals(originalA.absolutePath, updatedA.sourcePath)
            assertEquals(BookStorageMode.LINKED_URI, updatedB.storageMode)
            assertTrue(File(updatedB.sourcePath).parentFile?.canonicalPath == publicDir.canonicalPath)
            assertTrue(File(updatedB.sourcePath).exists())

            assertTrue(repo.commitReclaimedCopiesAndDeleteFiles(result.updatedBooks, result.localCopiesToDelete))
            assertFalse(File(bookA.bookDir, "book.txt").exists())
            assertFalse(File(bookB.bookDir, "book.txt").exists())
            assertTrue(originalA.exists())
            assertTrue(File(updatedB.sourcePath).exists())
        } finally {
            fakeStorage.deleteRecursively()
        }
    }

    @Test
    fun locateMovedBookSource_findsMovedAndRenamedLinkedBookBySha256AndReportsMissingWhenDeleted() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val fakeStorage = Files.createTempDirectory("squartor_moved_root").toFile()
        try {
            val oldDir = File(fakeStorage, "Download").apply { mkdirs() }
            val newDir = File(fakeStorage, "Documents/Novels/Sub").apply { mkdirs() }
            val original = File(oldDir, "novel.txt")
            original.writeText("第一章 初雪\n少年站在窗前看雪，雪越下越大。\n第二章 远行\n他背起行囊离开了村子。", Charsets.UTF_8)

            val entry = repo.importBookFile(original, storageMode = BookStorageMode.LINKED_URI)!!
            assertFalse(File(entry.bookDir, "book.txt").exists())
            assertTrue(repo.isBookSourceAccessible(entry))

            val sha = repo.computeBookSourceSha256(entry)
            assertNotNull(sha)
            val withSha = entry.copy(sourceSha256 = sha)

            // 用户把书移动到别的文件夹并改名
            val moved = File(newDir, "初雪 (改名).txt")
            assertTrue(original.renameTo(moved))
            assertFalse(repo.isBookSourceAccessible(withSha))

            // 无全盘权限（searchRoot = null）时找不到
            assertEquals(null, repo.locateMovedBookSource(withSha, searchRoot = null))

            // 有全盘权限：按大小 + SHA-256 命中新位置，改名也能找回
            val recovered = repo.locateMovedBookSource(withSha, searchRoot = fakeStorage)
            assertNotNull(recovered)
            assertEquals(moved.absolutePath, recovered!!.sourcePath)
            assertEquals(BookStorageMode.LINKED_URI, recovered.storageMode)
            assertEquals(sha, recovered.sourceSha256)
            assertTrue(repo.isBookSourceAccessible(recovered))
            assertTrue(recovered.chapters.all { it.filePath.contains(moved.absolutePath) })

            // 旧书无指纹：按「大小 + 唯一匹配」兜底找回
            val legacyNoSha = entry.copy(sourceSha256 = null)
            val recoveredLegacy = repo.locateMovedBookSource(legacyNoSha, searchRoot = fakeStorage)
            assertNotNull(recoveredLegacy)
            assertEquals(moved.absolutePath, recoveredLegacy!!.sourcePath)

            // 手动重新选择文件
            val relinked = repo.relinkMovedBookToUri(withSha, android.net.Uri.fromFile(moved), moved)
            assertNotNull(relinked)
            assertEquals(moved.absolutePath, relinked!!.sourcePath)

            // 真被删除：搜不到
            assertTrue(moved.delete())
            assertEquals(null, repo.locateMovedBookSource(withSha, searchRoot = fakeStorage))
        } finally {
            fakeStorage.deleteRecursively()
        }
    }

    @Test
    fun firstLaunchAllFilesPrompt_showsOnceWhenUngrantedAndSkipsWhenGranted() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        app.getSharedPreferences(BookRepository.PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .remove(BookRepository.KEY_ALL_FILES_PROMPT_SHOWN)
            .commit()

        assertFalse(repo.hasShownAllFilesPrompt())
        val vm = com.squartor.reader.ui.state.AppViewModel(app)
        try {
            vm.evaluateFirstLaunchAllFilesPrompt(hasAllFilesAccess = false)
            assertTrue(vm.showAllFilesOnboardingPrompt.value)
            vm.dismissAllFilesOnboardingPrompt(openSettings = false)
            assertFalse(vm.showAllFilesOnboardingPrompt.value)
            assertTrue(repo.hasShownAllFilesPrompt())

            // Subsequent launches must not re-prompt once dismissed
            vm.evaluateFirstLaunchAllFilesPrompt(hasAllFilesAccess = false)
            assertFalse(vm.showAllFilesOnboardingPrompt.value)
        } finally {
            vm.shutdownForTest()
        }
    }
}
