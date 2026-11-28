package com.squartor.reader.data

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class BookSearchAndGalleryEngineTest {

    private fun encodePng(width: Int, height: Int): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val r = (x * 37 + y * 13) and 0xFF
                val g = (x * 19 + y * 53) and 0xFF
                val b = (x * 71 + y * 29) and 0xFF
                bmp.setPixel(x, y, Color.rgb(r, g, b))
            }
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    private fun buildRichTestEpub(target: File) {
        val containerXml = """<?xml version="1.0"?>
            <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
              <rootfiles>
                <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
              </rootfiles>
            </container>""".trimIndent()

        val opfXml = """<?xml version="1.0" encoding="utf-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" unique-identifier="bookid" version="3.0">
              <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                <dc:title>星辰测试集</dc:title>
                <dc:creator>测试作者</dc:creator>
                <dc:description>&lt;p&gt;这是一部关于&lt;b&gt;星辰&lt;/b&gt;与远方的测试小说。&lt;/p&gt;</dc:description>
                <dc:publisher>银河出版社</dc:publisher>
                <dc:date>2026-05-01</dc:date>
                <dc:language>zh-CN</dc:language>
                <dc:subject>科幻, 轻小说</dc:subject>
              </metadata>
              <manifest>
                <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                <item id="ch0" href="Text/ch0.xhtml" media-type="application/xhtml+xml"/>
                <item id="ch1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
                <item id="ch2" href="Text/ch2.xhtml" media-type="application/xhtml+xml"/>
                <item id="color0" href="Images/color_01.png" media-type="image/png"/>
                <item id="icon1" href="Images/icon.png" media-type="image/png"/>
                <item id="illust2" href="Images/illust_02.png" media-type="image/png"/>
              </manifest>
              <spine toc="ncx">
                <itemref idref="ch0"/>
                <itemref idref="ch1"/>
                <itemref idref="ch2"/>
              </spine>
            </package>""".trimIndent()

        val tocNcx = """<?xml version="1.0" encoding="utf-8"?>
            <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
              <navMap>
                <navPoint id="n0" playOrder="1"><navLabel><text>卷首彩页</text></navLabel><content src="Text/ch0.xhtml"/></navPoint>
                <navPoint id="n1" playOrder="2"><navLabel><text>第一章 启程</text></navLabel><content src="Text/ch1.xhtml"/></navPoint>
                <navPoint id="n2" playOrder="3"><navLabel><text>第二章 归途</text></navLabel><content src="Text/ch2.xhtml"/></navPoint>
              </navMap>
            </ncx>""".trimIndent()

        val ch0Html = """<html><body><img src="../Images/color_01.png" alt="彩页"/></body></html>"""
        val ch1Html = """<html><body>
            <h1>第一章 启程</h1>
            <img src="../Images/icon.png" alt="装饰"/>
            <p>第一段是铺垫，讲述少年在小镇的日常。</p>
            <p>第二段里，遥远的星辰在夜空中悄然亮起，指引方向。</p>
            </body></html>""".trimIndent()
        val ch2Html = """<html><body>
            <h1>第二章 归途</h1>
            <p>风吹过原野，星辰再次照亮旅人的归路。</p>
            <img src="../Images/illust_02.png" alt="插画二"/>
            </body></html>""".trimIndent()

        ZipOutputStream(target.outputStream()).use { zos ->
            fun putText(name: String, text: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            fun putBytes(name: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
            putText("META-INF/container.xml", containerXml)
            putText("OEBPS/content.opf", opfXml)
            putText("OEBPS/toc.ncx", tocNcx)
            putText("OEBPS/Text/ch0.xhtml", ch0Html)
            putText("OEBPS/Text/ch1.xhtml", ch1Html)
            putText("OEBPS/Text/ch2.xhtml", ch2Html)
            putBytes("OEBPS/Images/color_01.png", encodePng(240, 320))
            putBytes("OEBPS/Images/icon.png", encodePng(16, 16))
            putBytes("OEBPS/Images/illust_02.png", encodePng(320, 400))
        }
    }

    @Test
    fun extractCleanBookmarkSentence_skipsShortLeadingFragmentAndNeverOutputsEllipsis() {
        val withLeadingFragment = "半句残片。夜风吹过长街，灯火依次亮起。后半句。"
        val extracted = BookSearchAndGalleryEngine.extractCleanBookmarkSentence(withLeadingFragment)
        assertEquals("夜风吹过长街，灯火依次亮起。", extracted)
        assertFalse(extracted.contains("..."))
        assertFalse(extracted.contains("…"))

        val longSentence = "在漫长而寒冷的冬夜里，人们沿着古老的石板路缓缓前行，直到远方塔楼上的钟声在晨雾中敲响。"
        val clauseCut = BookSearchAndGalleryEngine.extractCleanBookmarkSentence(longSentence)
        assertTrue(clauseCut.length <= 42)
        assertTrue(clauseCut.isNotEmpty())
        assertFalse(clauseCut.contains("..."))
        assertFalse(clauseCut.contains("…"))

        val runOn = "甲乙丙丁戊己庚辛壬癸子丑寅卯辰巳午未申酉戌亥天地玄黄宇宙洪荒日月盈昃辰宿列张寒来暑往"
        val hardCut = BookSearchAndGalleryEngine.extractCleanBookmarkSentence(runOn)
        assertTrue(hardCut.length <= 42)
        assertFalse(hardCut.contains("..."))
        assertFalse(hardCut.contains("…"))
    }

    @Test
    fun extractAnchorFingerprint_extractsFirst24NonWhitespaceChars() {
        val text = "  第一行\n\u3000正文开始，一共超过二十四个非空白字符用于重分页对齐测试。 "
        val fp = BookSearchAndGalleryEngine.extractAnchorFingerprint(text)
        assertEquals(24, fp.length)
        assertFalse(fp.any { it.isWhitespace() || it == '\u3000' })
        assertTrue(fp.startsWith("第一行正文开始"))
    }

    @Test
    fun epubMetaSearchAndImageGallery_workEndToEndWithAccurateOffsets() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val tempRoot = Files.createTempDirectory("search_gallery_epub").toFile()
        try {
            val epubFile = File(tempRoot, "stars.epub")
            buildRichTestEpub(epubFile)
            val bookDir = File(tempRoot, "book_dir")
            val book = EpubStreamEngine.importEpub(
                sourceFile = epubFile,
                bookDir = bookDir,
                id = "epub-search-1",
                storageMode = BookStorageMode.LINKED_URI,
            )

            // OPF metadata extracted on import
            assertEquals("这是一部关于星辰与远方的测试小说。", book.synopsis)
            assertEquals("银河出版社", book.publisher)
            assertEquals("2026-05-01", book.publishDate)
            assertEquals("zh-CN", book.language)
            assertEquals(listOf("科幻", "轻小说"), book.tags)

            // Extended meta & character counts
            val extMeta = BookSearchAndGalleryEngine.extractExtendedMeta(book)
            assertEquals("银河出版社", extMeta.publisher)
            assertTrue(extMeta.totalCharCount >= extMeta.pureTextCharCount)
            assertTrue(extMeta.pureTextCharCount > 0)

            // Spine-ordered image gallery filters out 16x16 icon and identifies front color page
            val images = BookSearchAndGalleryEngine.listBookImages(book)
            assertEquals(2, images.size)
            assertTrue(images[0].imageSrc.contains("color_01.png"))
            assertTrue(images[0].isColorPage)
            assertEquals(0, images[0].chapterIndex)
            assertTrue(images[1].imageSrc.contains("illust_02.png"))
            assertFalse(images[1].isColorPage)
            assertEquals(2, images[1].chapterIndex)

            // Streaming search matches chapter offsets consistent with NativeStaticLayoutPager
            val hits = BookSearchAndGalleryEngine.searchBookFlow(book, "星辰").last()
            assertEquals(2, hits.size)
            assertEquals(1, hits[0].chapterIndex)
            assertEquals("星辰", hits[0].matchText)
            assertFalse(hits[0].beforeText.contains("..."))
            assertFalse(hits[0].afterText.contains("…"))
            assertEquals(2, hits[1].chapterIndex)

            val ch1Blocks = EpubStreamEngine.readChapterBlocks(book.chapters[1], book.sourcePath)
                .map { b ->
                    com.squartor.reader.ui.reader.ReaderBlockItem(
                        kind = b.kind,
                        text = b.text,
                        imageSrc = b.imageSrc,
                        inlineSpans = b.inlineSpans,
                        align = b.align,
                        noIndent = b.noIndent,
                    )
                }
            val ch1Pages = NativeStaticLayoutPager.paginateChapter(
                context = app,
                chapterIndex = 1,
                chapterTitle = book.chapters[1].title,
                blocks = ch1Blocks,
                style = ReadingStyle(),
                contentWidthPx = 900,
                contentHeightPx = 1500,
                density = 2.5f,
            )
            val landedPage = NativeStaticLayoutPager.findPageIndexForCharOffset(ch1Pages, hits[0].charOffset)
            assertTrue(ch1Pages[landedPage].plainSnippet.contains("星辰"))
        } finally {
            BookSearchAndGalleryEngine.clearCache()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun txtStreamingSearchAndExtendedMeta_returnExactHitsAndCounts() = runBlocking {
        val tempRoot = Files.createTempDirectory("search_gallery_txt").toFile()
        try {
            val txtFile = File(tempRoot, "snow.txt")
            txtFile.writeText(
                "第一章 雪夜\n北风卷地，雪夜里灯火通明。\n\n第二章 晴空\n雪夜已过，迎来晨曦。",
                Charsets.UTF_8,
            )
            val bookDir = File(tempRoot, "book_dir")
            val book = TxtStreamEngine.importTxt(
                sourceFile = txtFile,
                bookDir = bookDir,
                id = "txt-search-1",
                storageMode = BookStorageMode.LINKED_URI,
            )

            val hits = BookSearchAndGalleryEngine.searchBookFlow(book, "雪夜").last()
            assertTrue(hits.size >= 2)
            assertTrue(hits.all { it.matchText == "雪夜" })
            assertTrue(hits.none { it.beforeText.contains("...") || it.afterText.contains("…") })

            val meta = BookSearchAndGalleryEngine.extractExtendedMeta(book)
            assertTrue(meta.totalCharCount >= meta.pureTextCharCount)
            assertTrue(meta.pureTextCharCount > 0)
            assertTrue(BookSearchAndGalleryEngine.listBookImages(book).isEmpty())
        } finally {
            BookSearchAndGalleryEngine.clearCache()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun dictionaryEngine_resolvesCharacterNoteBuiltInLexiconAndBookContext() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val tempRoot = Files.createTempDirectory("dict_lookup_test").toFile()
        try {
            val epubFile = File(tempRoot, "stars.epub")
            buildRichTestEpub(epubFile)
            val bookDir = File(tempRoot, "book_dir")
            val book = EpubStreamEngine.importEpub(
                sourceFile = epubFile,
                bookDir = bookDir,
                id = "epub-dict-1",
                storageMode = BookStorageMode.LINKED_URI,
            )

            val charNotes = listOf(
                CharacterNote(
                    id = "char-1",
                    bookId = book.id,
                    name = "少年",
                    note = "本作主角，住在小镇。",
                ),
            )
            val charHit = ReaderDictionaryEngine.lookup(app, book, "少年", charNotes)
            assertEquals("本作主角，住在小镇。", charHit.characterNote?.note)
            assertEquals(1, charHit.bookContext?.firstChapterIndex)
            assertEquals(1, charHit.bookContext?.occurrenceCount)

            val lexiconHit = ReaderDictionaryEngine.lookup(app, book, "「星辰」", charNotes)
            assertEquals("星辰", lexiconHit.word)
            assertTrue(!lexiconHit.builtInDefinition.isNullOrBlank())
            assertEquals(1, lexiconHit.bookContext?.firstChapterIndex)
            assertEquals(2, lexiconHit.bookContext?.occurrenceCount)
            assertTrue(lexiconHit.bookContext?.firstSnippet?.contains("星辰") == true)
        } finally {
            BookSearchAndGalleryEngine.clearCache()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun ttsController_splitsSentencesWithExactOffsets() {
        val chapterText = "第一句开始了！  第二句紧随其后，「引语里也有感叹号！」\n最后一句结束。"
        val spans = ReaderTtsController.splitSentences(chapterText)
        assertEquals(3, spans.size)
        for (span in spans) {
            assertEquals(span.text, chapterText.substring(span.startOffset, span.endOffset))
        }
        assertEquals("第一句开始了！", spans[0].text)
        assertTrue(spans[1].text.contains("引语里也有感叹号！"))
        assertEquals("最后一句结束。", spans[2].text)
    }

    @Test
    fun annotationsAndCharacters_persistInBookDirSurviveClearCacheAndExportMarkdown() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        val extRoot = Files.createTempDirectory("ann_persist_test").toFile()
        try {
            val txtFile = File(extRoot, "notes.txt").apply {
                writeText("第一章 初遇\n风吹过庭院，落叶纷纷。", Charsets.UTF_8)
            }
            val book = repo.importBookFile(
                file = txtFile,
                storageMode = BookStorageMode.MANAGED_COPY,
            )!!
            assertTrue(repo.saveBooksSync(listOf(book)))

            val ann = ReaderAnnotation(
                id = "ann-1",
                bookId = book.id,
                chapterIndex = 0,
                startCharOffset = 6,
                endCharOffset = 18,
                quoteText = "风吹过庭院，落叶纷纷。",
                style = AnnotationStyle.underline,
                colorArgb = 0xFF7CB88E.toInt(),
                noteText = "开篇意境很好",
            )
            val charNote = CharacterNote(
                id = "ch-1",
                bookId = book.id,
                name = "主角",
                note = "故事叙述者",
            )
            repo.saveBookAnnotations(book.id, listOf(ann), book.bookDir)
            repo.saveCharacterNotes(book.id, listOf(charNote), book.bookDir)
            repo.saveColorSemantics(repo.loadColorSemantics() + (0xFF7CB88E.toInt() to "环境意象"))

            // Confirm NOT written to SharedPreferences
            val prefs = app.getSharedPreferences(BookRepository.PREFS_NAME, Context.MODE_PRIVATE)
            assertFalse(prefs.all.keys.any { it.contains("annotation") || it.contains("character") })

            // Confirm clearCache does NOT delete annotations.json or characters.json
            repo.clearCache(validBooks = listOf(book), allowOrphanCleanup = true, preservePickerCaches = true)
            assertEquals(1, repo.loadBookAnnotations(book.id, book.bookDir).size)
            assertEquals(1, repo.loadCharacterNotes(book.id, book.bookDir).size)

            val md = repo.exportBookAnnotationsMarkdown(
                book = book,
                annotations = repo.loadBookAnnotations(book.id, book.bookDir),
                colorSemantics = repo.loadColorSemantics(),
                characterNotes = repo.loadCharacterNotes(book.id, book.bookDir),
            )
            assertTrue(md.contains("《${book.title}》"))
            assertTrue(md.contains("环境意象 · 下划线"))
            assertTrue(md.contains("风吹过庭院，落叶纷纷。"))
            assertTrue(md.contains("开篇意境很好"))
            assertTrue(md.contains("主角"))
        } finally {
            extRoot.deleteRecursively()
        }
    }
}
