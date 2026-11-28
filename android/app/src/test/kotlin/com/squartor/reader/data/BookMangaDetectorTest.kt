package com.squartor.reader.data

import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.ui.reader.ReaderBlockItem
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookMangaDetectorTest {

    private fun makeBook(
        id: String = "book-1",
        format: BookFormat = BookFormat.epub,
        chapters: List<ReaderChapter>,
        wordCount: Int? = null,
        pureTextCharCount: Int? = null,
    ): BookEntry = BookEntry(
        id = id,
        title = "测试书名",
        author = "作者",
        format = format,
        bookDir = "/tmp/$id",
        sourcePath = "/tmp/$id/book.${format.name}",
        importedAtMillis = 1_000L,
        chapters = chapters,
        wordCount = wordCount,
        pureTextCharCount = pureTextCharCount,
    )

    private fun imageBlocks(src: String = "sq-epub://book/images/p01.jpg", caption: String? = null): List<ReaderBlockItem> {
        val out = mutableListOf<ReaderBlockItem>()
        if (caption != null) {
            out.add(ReaderBlockItem(kind = "heading", text = caption))
        }
        out.add(ReaderBlockItem(kind = "image", text = src, imageSrc = src))
        return out
    }

    @Test
    fun txtBooks_areAlwaysVetoedEvenWithPageNumberedTitlesAndImageSignals() {
        val chapters = List(30) { idx ->
            ReaderChapter(title = "第 ${"%03d".format(idx + 1)} 頁", href = "ch$idx", filePath = "txt://ch$idx")
        }
        val txtBook = makeBook(
            format = BookFormat.txt,
            chapters = chapters,
            wordCount = null,
            pureTextCharCount = 0,
        )

        assertTrue(BookMangaDetector.isDefinitelyProseBook(txtBook))
        assertFalse(BookMangaDetector.isMangaBook(txtBook))
        assertFalse(
            BookMangaDetector.resolveRuntimeMangaMode(
                txtBook,
                mapOf(
                    3 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                    4 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                    5 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                ),
            ),
        )
    }

    @Test
    fun legacy145MbMangaWithSynthesizedWordCount_isRecognizedAsMangaAndToleratesSingleColophonPage() {
        // Legacy DB manga regression: 220 pages ("第 001 頁..第 220 頁")
        // stored archive-size-synthesized book.wordCount = 58_035_000 while pureTextCharCount == null
        // and every chapter.wordCount == null. Must NEVER be vetoed as prose!
        val mangaChapters = List(220) { idx ->
            ReaderChapter(
                title = "第 ${"%03d".format(idx + 1)} 頁",
                href = "p$idx.xhtml",
                filePath = "sq-epub://manga_sample#p$idx.xhtml",
                wordCount = null,
            )
        }
        val legacy145MbManga = makeBook(
            id = "takopi-v1",
            chapters = mangaChapters,
            wordCount = 58_035_000,
            pureTextCharCount = null,
        )

        assertFalse(BookMangaDetector.isDefinitelyProseBook(legacy145MbManga))
        assertTrue(BookMangaDetector.isMangaBook(legacy145MbManga))
        assertTrue(BookMangaDetector.resolveRuntimeMangaMode(legacy145MbManga, emptyMap()))

        // Turning to a single 250-char copyright/colophon page at the end must NOT flip a 220-page manga into novel mode
        val colophonText = "本书中文电子版版权归原著作者与出版社共同所有，未经书面授权严禁以任何形式转载、复制或用于商业传播。发行日期二零二四年五月，初版第一刷，定价与书号详见封底条形码与官方出版目录说明，感谢各位读者一路以来的支持与厚爱，敬请期待下一卷单行本发售。"
        assertTrue(colophonText.length >= 100)
        val colophonSignal = BookMangaDetector.classifyChapterBlocks(
            listOf(ReaderBlockItem(kind = "paragraph", text = colophonText)),
        )
        assertEquals(BookMangaDetector.ChapterContentSignal.Prose, colophonSignal)
        assertTrue(
            "Single colophon/afterword page must not flip strong per-page manga back to novel",
            BookMangaDetector.resolveRuntimeMangaMode(legacy145MbManga, mapOf(219 to colophonSignal)),
        )
    }

    @Test
    fun koxMoe220PageManga_survivesPollutedPureTextCacheLowPerPageHeadersAndSingleCreditPage() {
        val baseChapters = List(220) { idx ->
            ReaderChapter(
                title = if (idx == 0) "第\u00A0001\u00A0頁" else if (idx == 1) "第　002　頁" else "第 ${"%03d".format(idx + 1)} 頁",
                href = "p$idx.xhtml",
                filePath = "sq-epub://kox#p$idx.xhtml",
                wordCount = null,
            )
        }

        // 1. Legacy DB cached polluted pureTextCharCount = 58_035_000 (copied from old fileSizeBytes * 0.38)
        //    with all chapter.wordCount == null
        val pollutedCacheManga = makeBook(
            id = "kox-polluted-pure",
            chapters = baseChapters,
            wordCount = 58_035_000,
            pureTextCharCount = 58_035_000,
        )
        assertFalse(BookMangaDetector.isDefinitelyProseBook(pollutedCacheManga))
        assertTrue(BookMangaDetector.isMangaBook(pollutedCacheManga))
        assertTrue(BookMangaDetector.resolveRuntimeMangaMode(pollutedCacheManga, emptyMap()))

        // 2. Per-page small HTML headers/footers (15 chars/page * 220 pages = 3_300 > 2_000, avg 15 < 60)
        val headerNoiseManga = makeBook(
            id = "kox-header-noise",
            chapters = baseChapters.map { it.copy(wordCount = 15) },
            wordCount = 3_300,
            pureTextCharCount = 3_300,
        )
        assertFalse(BookMangaDetector.isDefinitelyProseBook(headerNoiseManga))
        assertTrue(BookMangaDetector.isMangaBook(headerNoiseManga))
        assertTrue(BookMangaDetector.resolveRuntimeMangaMode(headerNoiseManga, emptyMap()))

        // 3. Single >500-word Kox.moe credit/copyright page among 220 manga pages (proseChapterCount = 1 < 2, avg < 60)
        val singleCreditPageManga = makeBook(
            id = "kox-single-credit",
            chapters = baseChapters.mapIndexed { idx, ch ->
                ch.copy(wordCount = if (idx == 219) 850 else 10)
            },
            wordCount = 3_040,
            pureTextCharCount = 3_040,
        )
        assertFalse(BookMangaDetector.isDefinitelyProseBook(singleCreditPageManga))
        assertTrue(BookMangaDetector.isMangaBook(singleCreditPageManga))
        assertTrue(BookMangaDetector.resolveRuntimeMangaMode(singleCreditPageManga, emptyMap()))
    }

    @Test
    fun legacyUnnumberedMangaWithSynthesizedWordCount_activatesAfterThreeLateImageOnlyChapters() {
        val chapters = List(40) { idx ->
            ReaderChapter(
                title = "vol01_sheet_$idx",
                href = "s$idx.xhtml",
                filePath = "sq-epub://legacy_manga#s$idx.xhtml",
                wordCount = null,
            )
        }
        val legacyUnnumberedManga = makeBook(
            id = "legacy-unnumbered-manga",
            chapters = chapters,
            wordCount = 30_000_000,
            pureTextCharCount = null,
        )

        assertFalse(BookMangaDetector.isDefinitelyProseBook(legacyUnnumberedManga))
        assertFalse(BookMangaDetector.isMangaBook(legacyUnnumberedManga))
        // Front-matter + only 2 late chapters is not enough
        assertFalse(
            BookMangaDetector.resolveRuntimeMangaMode(
                legacyUnnumberedManga,
                mapOf(
                    0 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                    1 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                    3 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                    4 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                ),
            ),
        )
        // 3+ distinct late ImageOnly chapters (chIdx >= 3) with 0 Prose activates Manga Mode
        assertTrue(
            BookMangaDetector.resolveRuntimeMangaMode(
                legacyUnnumberedManga,
                mapOf(
                    3 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                    4 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                    5 to BookMangaDetector.ChapterContentSignal.ImageOnly,
                ),
            ),
        )
    }

    @Test
    fun lightNovelEpubWithCoverAndColorInserts_neverMisclassifiedWhenVerifiedMetadataPresent() {
        val chapters = listOf(
            ReaderChapter(title = "封面", href = "cover.xhtml", filePath = "sq-epub://x#cover.xhtml", wordCount = null),
            ReaderChapter(title = "彩插 1", href = "color1.xhtml", filePath = "sq-epub://x#color1.xhtml", wordCount = null),
            ReaderChapter(title = "彩插 2", href = "color2.xhtml", filePath = "sq-epub://x#color2.xhtml", wordCount = null),
            ReaderChapter(title = "序章", href = "c0.xhtml", filePath = "sq-epub://x#c0.xhtml", wordCount = 1_200),
            ReaderChapter(title = "第一章 旅途", href = "c1.xhtml", filePath = "sq-epub://x#c1.xhtml", wordCount = 8_500),
            ReaderChapter(title = "第二章 魔女", href = "c2.xhtml", filePath = "sq-epub://x#c2.xhtml", wordCount = 9_100),
            ReaderChapter(title = "第三章 街道", href = "c3.xhtml", filePath = "sq-epub://x#c3.xhtml", wordCount = 7_400),
            ReaderChapter(title = "第四章 终幕", href = "c4.xhtml", filePath = "sq-epub://x#c4.xhtml", wordCount = 6_200),
            ReaderChapter(title = "后记", href = "after.xhtml", filePath = "sq-epub://x#after.xhtml", wordCount = 900),
        )
        // 1. Newly imported light novel with pureTextCharCount = 85_000
        val novelByPureText = makeBook(chapters = chapters.map { it.copy(wordCount = null) }, wordCount = 85_000, pureTextCharCount = 85_000)
        // 2. Newly imported light novel with single chapter wordCount = 4_000
        val novelBySingleChapterWords = makeBook(
            chapters = chapters.mapIndexed { idx, ch -> if (idx == 4) ch.copy(wordCount = 4_000) else ch.copy(wordCount = null) },
            wordCount = null,
            pureTextCharCount = null,
        )
        // 3. Light novel with many short verified chapters summing > 2_000 (each <= 500)
        val novelByVerifiedChapterSum = makeBook(
            chapters = List(12) { idx ->
                ReaderChapter(title = "第 ${idx + 1} 节", href = "s$idx.xhtml", filePath = "sq-epub://x#s$idx.xhtml", wordCount = 260)
            },
            wordCount = null,
            pureTextCharCount = null,
        )
        // 4. Even if a newly imported novel had 20 numeric chapter titles ("001".."020"), verified dense per-chapter words veto manga mode.
        val numericTitleNovel = makeBook(
            chapters = List(20) { idx ->
                ReaderChapter(title = "%03d".format(idx + 1), href = "c$idx.xhtml", filePath = "sq-epub://x#c$idx.xhtml", wordCount = 300)
            },
            wordCount = 6_000,
            pureTextCharCount = 6_000,
        )

        val frontMatterSignals = mapOf(
            0 to BookMangaDetector.ChapterContentSignal.ImageOnly,
            1 to BookMangaDetector.ChapterContentSignal.ImageOnly,
            2 to BookMangaDetector.ChapterContentSignal.ImageOnly,
        )

        assertTrue(BookMangaDetector.isDefinitelyProseBook(novelByPureText))
        assertFalse(BookMangaDetector.isMangaBook(novelByPureText))
        assertFalse(BookMangaDetector.resolveRuntimeMangaMode(novelByPureText, frontMatterSignals))

        assertTrue(BookMangaDetector.isDefinitelyProseBook(novelBySingleChapterWords))
        assertFalse(BookMangaDetector.isMangaBook(novelBySingleChapterWords))
        assertFalse(BookMangaDetector.resolveRuntimeMangaMode(novelBySingleChapterWords, frontMatterSignals))

        assertTrue(BookMangaDetector.isDefinitelyProseBook(novelByVerifiedChapterSum))
        assertFalse(BookMangaDetector.isMangaBook(novelByVerifiedChapterSum))
        assertFalse(BookMangaDetector.resolveRuntimeMangaMode(novelByVerifiedChapterSum, frontMatterSignals))

        assertTrue(BookMangaDetector.isDefinitelyProseBook(numericTitleNovel))
        assertFalse(BookMangaDetector.isMangaBook(numericTitleNovel))
        assertFalse(BookMangaDetector.resolveRuntimeMangaMode(numericTitleNovel, frontMatterSignals))
    }

    @Test
    fun legacyLightNovelWithUnverifiedWordCount_coverAndColorInsertsNeverTriggerOrOneWayLockMangaMode() {
        // Legacy DB light novel: wordCount = 120_000, pureTextCharCount = null, chapter.wordCount = null,
        // 16 chapters starting with Cover / Color Inserts / Prologue / Chapter 1...
        val chapters = List(16) { idx ->
            ReaderChapter(
                title = when (idx) {
                    0 -> "封面"
                    1 -> "扉页彩插"
                    2 -> "人物介绍"
                    3 -> "序章"
                    else -> "第 ${idx - 3} 章"
                },
                href = "ch$idx.xhtml",
                filePath = "sq-epub://legacy#ch$idx.xhtml",
                wordCount = null,
            )
        }
        val legacyNovel = makeBook(chapters = chapters, wordCount = 120_000, pureTextCharCount = null)
        assertFalse(BookMangaDetector.isDefinitelyProseBook(legacyNovel))
        assertFalse(BookMangaDetector.isMangaBook(legacyNovel))

        // Opening chapter 0 (Cover) and flipping through chapters 1 & 2 (Color Inserts) MUST stay false.
        val signals = linkedMapOf<Int, BookMangaDetector.ChapterContentSignal>()
        signals[0] = BookMangaDetector.classifyChapterBlocks(imageBlocks("cover.jpg"))
        assertFalse(BookMangaDetector.resolveRuntimeMangaMode(legacyNovel, signals))

        signals[1] = BookMangaDetector.classifyChapterBlocks(imageBlocks("color1.jpg", caption = "彩插 01"))
        signals[2] = BookMangaDetector.classifyChapterBlocks(imageBlocks("color2.jpg", caption = "彩插 02"))
        assertEquals(BookMangaDetector.ChapterContentSignal.ImageOnly, signals[0])
        assertEquals(BookMangaDetector.ChapterContentSignal.ImageOnly, signals[1])
        assertEquals(BookMangaDetector.ChapterContentSignal.ImageOnly, signals[2])
        assertFalse(
            "First 3 front-matter chapters (chIdx < 3) must NEVER activate Manga Mode",
            BookMangaDetector.resolveRuntimeMangaMode(legacyNovel, signals),
        )

        // Even if a legacy novel unusually has 6 frontispiece illustrations (ch0..ch5), loading prose at ch6
        // MUST bidirectionally self-correct back to false instead of one-way locking into Manga Mode.
        signals[3] = BookMangaDetector.ChapterContentSignal.ImageOnly
        signals[4] = BookMangaDetector.ChapterContentSignal.ImageOnly
        signals[5] = BookMangaDetector.ChapterContentSignal.ImageOnly
        assertTrue(BookMangaDetector.resolveRuntimeMangaMode(legacyNovel, signals))

        val proseParagraph = "清晨的薄雾笼罩在古老城墙与石板街之间，旅人背起装着羽毛笔、旧地图与旅行日记的皮革行囊，缓缓推开旅馆沉重的橡木大门，望向远处微亮的晨曦与屋檐上升起的袅袅炊烟，迈出脚步开始了崭新的漫长旅途。"
        assertTrue(proseParagraph.length > 80)
        val proseChapterBlocks = listOf(
            ReaderBlockItem(kind = "heading", text = "第一章 启程"),
            ReaderBlockItem(kind = "paragraph", text = proseParagraph),
        )
        signals[6] = BookMangaDetector.classifyChapterBlocks(proseChapterBlocks)
        assertEquals(BookMangaDetector.ChapterContentSignal.Prose, signals[6])
        assertFalse(
            "Observing ANY prose chapter must immediately correct Manga Mode back to false",
            BookMangaDetector.resolveRuntimeMangaMode(legacyNovel, signals),
        )
    }

    @Test
    fun trueMangaEpub_detectedByBroadenedPageNumberTitlesAndPureCharCount() {
        // Standard & broadened per-page titled manga ("第 001 頁" / "Page 001" / "img_001" / "pic-1" / "p.1" / "001")
        val titledMangaChapters = List(24) { idx ->
            val title = when (idx % 6) {
                0 -> "第 ${"%03d".format(idx + 1)} 頁"
                1 -> "Page ${idx + 1}"
                2 -> "img_${"%03d".format(idx + 1)}"
                3 -> "pic-${idx + 1}"
                4 -> "p.${idx + 1}"
                else -> "%03d".format(idx + 1)
            }
            ReaderChapter(title = title, href = "p$idx.xhtml", filePath = "sq-epub://m#p$idx.xhtml")
        }
        val titledManga = makeBook(chapters = titledMangaChapters, wordCount = null, pureTextCharCount = null)
        assertTrue(BookMangaDetector.isMangaBook(titledManga))
        assertTrue(BookMangaDetector.resolveRuntimeMangaMode(titledManga, emptyMap()))

        // Pure-image unnumbered manga with pureTextCharCount <= 300 and >= 8 chapters
        val unnumberedChapters = List(12) { idx ->
            ReaderChapter(title = "scan_sheet_$idx", href = "s$idx.xhtml", filePath = "sq-epub://m2#s$idx.xhtml")
        }
        val pureImageManga = makeBook(chapters = unnumberedChapters, wordCount = null, pureTextCharCount = 0)
        assertTrue(BookMangaDetector.isMangaBook(pureImageManga))
        assertTrue(BookMangaDetector.resolveRuntimeMangaMode(pureImageManga, emptyMap()))

        // Static manga with 2+ prose chapters outnumbering ImageOnly still revokes (protects numeric-titled legacy novels)
        assertFalse(
            BookMangaDetector.resolveRuntimeMangaMode(
                titledManga,
                mapOf(
                    0 to BookMangaDetector.ChapterContentSignal.Prose,
                    1 to BookMangaDetector.ChapterContentSignal.Prose,
                ),
            ),
        )
    }

    @Test
    fun classifyChapterBlocks_distinguishesImageOnlyProseAndNeutralAccurately() {
        assertEquals(
            BookMangaDetector.ChapterContentSignal.Neutral,
            BookMangaDetector.classifyChapterBlocks(emptyList()),
        )
        // Image block storing a long path inside block.text must NEVER be counted as prose text
        val longPath = "sq-epub:///storage/emulated/0/Books/very_long_folder_name/volume_01/images/page_0042_highres.webp"
        assertEquals(
            BookMangaDetector.ChapterContentSignal.ImageOnly,
            BookMangaDetector.classifyChapterBlocks(listOf(ReaderBlockItem(kind = "image", text = longPath, imageSrc = longPath))),
        )
        // Title-only divider without image -> Neutral
        assertEquals(
            BookMangaDetector.ChapterContentSignal.Neutral,
            BookMangaDetector.classifyChapterBlocks(listOf(ReaderBlockItem(kind = "heading", text = "第一部 星海"))),
        )
        // Short dialogue paragraphs summing >= 200 chars -> Prose
        val dialogueLines = List(6) { idx ->
            ReaderBlockItem(kind = "paragraph", text = "「第${idx + 1}句对话内容足够清晰自然，用来验证短对话累积字数达到长文本门槛。」")
        }
        assertEquals(
            BookMangaDetector.ChapterContentSignal.Prose,
            BookMangaDetector.classifyChapterBlocks(dialogueLines),
        )
        // Single paragraph > 80 chars even alongside an illustration -> Prose
        val illustratedParagraph = "即便这一页同时附带了一张精致的剧情插画，只要单段正文长度稳定超过八十个字符，阅读器也应当将其坚定识别为轻小说正文而非纯图漫画页面，确保排版页边距与底部留白完全不受影响，绝不误触发漫画模式。"
        assertTrue(illustratedParagraph.length > 80)
        val illustratedProse = listOf(
            ReaderBlockItem(kind = "image", text = "", imageSrc = "sq-epub://x/illu.jpg"),
            ReaderBlockItem(kind = "paragraph", text = illustratedParagraph),
        )
        assertEquals(
            BookMangaDetector.ChapterContentSignal.Prose,
            BookMangaDetector.classifyChapterBlocks(illustratedProse),
        )
    }

    @Test
    fun epubImport_populatesReliableWordCountAndPureTextCharCountForNovelsAndManga() {
        val tempRoot = Files.createTempDirectory("squartor_manga_detector_epub_test").toFile()
        try {
            // A. Light novel EPUB with cover + color insert + self-closing <script/> + prose chapters
            val novelEpub = File(tempRoot, "light_novel.epub")
            val longBodyParagraph = "银发少女沿着石板路缓缓走过被夕阳染成琥珀色的河畔广场，风吹动她的黑色三角帽与披风，书包里的旅行日记记录着沿途每一个不可思议的国度与旅人的故事。".repeat(8)
            ZipOutputStream(novelEpub.outputStream()).use { zos ->
                fun put(name: String, text: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(text.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put(
                    "META-INF/container.xml",
                    """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""",
                )
                put(
                    "OEBPS/content.opf",
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>轻小说测试卷</dc:title>
                        <dc:creator>测试作者</dc:creator>
                      </metadata>
                      <manifest>
                        <item id="c0" href="Text/cover.xhtml" media-type="application/xhtml+xml"/>
                        <item id="c1" href="Text/color.xhtml" media-type="application/xhtml+xml"/>
                        <item id="c2" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="c3" href="Text/ch2.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine>
                        <itemref idref="c0"/>
                        <itemref idref="c1"/>
                        <itemref idref="c2"/>
                        <itemref idref="c3"/>
                      </spine>
                    </package>
                    """.trimIndent(),
                )
                put("OEBPS/Text/cover.xhtml", "<html><head/><body class='cover'><img src='../Images/cover.jpg'/></body></html>")
                put("OEBPS/Text/color.xhtml", "<html><head><script src='x.js'/></head><body><img src='../Images/color.jpg'/></body></html>")
                put("OEBPS/Text/ch1.xhtml", "<html><head><style/></head><body><h1>第一章</h1><p>$longBodyParagraph</p></body></html>")
                put("OEBPS/Text/ch2.xhtml", "<html><head><script src='a.js'/></head><body><h1>第二章</h1><p>$longBodyParagraph</p><p>$longBodyParagraph</p></body></html>")
            }

            val novelBook = EpubStreamEngine.importEpub(novelEpub, File(tempRoot, "novel_dir"), "novel-1")
            assertNotNull(novelBook.wordCount)
            assertTrue("Novel wordCount should exceed 1500, got ${novelBook.wordCount}", (novelBook.wordCount ?: 0) > 1_500)
            assertNotNull(novelBook.pureTextCharCount)
            assertTrue((novelBook.chapters[2].wordCount ?: 0) > 500)
            assertTrue((novelBook.chapters[3].wordCount ?: 0) > 500)
            assertTrue(BookMangaDetector.isDefinitelyProseBook(novelBook))
            assertFalse(BookMangaDetector.isMangaBook(novelBook))

            // B. Pure-image unnumbered manga EPUB with 10 image-only chapters
            val mangaEpub = File(tempRoot, "pure_manga.epub")
            ZipOutputStream(mangaEpub.outputStream()).use { zos ->
                fun put(name: String, text: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(text.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put(
                    "META-INF/container.xml",
                    """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""",
                )
                val manifestItems = (1..10).joinToString("\n") { i ->
                    """<item id="p$i" href="Text/sheet_$i.xhtml" media-type="application/xhtml+xml"/>"""
                }
                val spineItems = (1..10).joinToString("\n") { i -> """<itemref idref="p$i"/>""" }
                put(
                    "OEBPS/content.opf",
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>漫画测试卷</dc:title></metadata>
                      <manifest>$manifestItems</manifest>
                      <spine>$spineItems</spine>
                    </package>
                    """.trimIndent(),
                )
                for (i in 1..10) {
                    put("OEBPS/Text/sheet_$i.xhtml", "<html><head><title>sheet_$i</title></head><body><img src='../Images/$i.jpg'/></body></html>")
                }
            }

            val mangaBook = EpubStreamEngine.importEpub(mangaEpub, File(tempRoot, "manga_dir"), "manga-1")
            assertNull("Pure-image manga must not synthesize bogus wordCount", mangaBook.wordCount)
            assertEquals(0, mangaBook.pureTextCharCount)
            assertFalse(BookMangaDetector.isDefinitelyProseBook(mangaBook))
            assertTrue(BookMangaDetector.isMangaBook(mangaBook))
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
