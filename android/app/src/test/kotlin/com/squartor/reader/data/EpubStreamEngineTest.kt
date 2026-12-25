package com.squartor.reader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubStreamEngineTest {

    @Test
    fun normalizeAndResolveEpubHref_handlesRelativeSegmentsAndExcessiveDotDot() {
        assertEquals(
            "OEBPS/Images/cover.jpg",
            EpubStreamEngine.resolveEpubHref("OEBPS/Text", "../Images/cover.jpg"),
        )
        assertEquals(
            "Images/cover.jpg",
            EpubStreamEngine.resolveEpubHref("OEBPS/Text", "../../../Images/cover.jpg"),
        )
        assertEquals(
            "OEBPS/Text/ch2.xhtml#sec-2",
            EpubStreamEngine.resolveEpubHref("OEBPS/Text", "./ch2.xhtml#sec-2"),
        )
    }

    @Test
    fun findZipEntry_matchesSegmentBoundariesWithoutSubstringFalsePositives() {
        val entries = listOf(
            ZipEntry("OEBPS/Images/my_cover.jpg"),
            ZipEntry("OEBPS/Images/11.jpg"),
            ZipEntry("OEBPS/Images/ch1/fig1.png"),
        )

        // Must NOT false-match my_cover.jpg when looking for cover.jpg
        assertNull(EpubStreamEngine.findZipEntry(entries, "cover.jpg"))

        // Must NOT false-match 11.jpg when looking for 1.jpg
        assertNull(EpubStreamEngine.findZipEntry(entries, "1.jpg"))

        // Excess ../ stripped to Images/ch1/fig1.png MUST match OEBPS/Images/ch1/fig1.png on '/' boundary
        val matched = EpubStreamEngine.findZipEntry(entries, "Images/ch1/fig1.png")
        assertNotNull(matched)
        assertEquals("OEBPS/Images/ch1/fig1.png", matched?.name)
    }

    @Test
    fun parseHtmlToBlocks_preservesInlineStylesAlignmentAndExactOffsets() {
        val html = """
            <html><body>
              <h2 style="text-align: center">第一章 序幕</h2>
              <p>这是   <b>加粗<i>斜体</i></b> 与 <span style="text-decoration: underline;">下划线</span> 以及 <code>inline()</code> 测试。</p>
              <blockquote><p>引用段落内容</p></blockquote>
            </body></html>
        """.trimIndent()

        val blocks = EpubStreamEngine.parseHtmlToBlocks(
            html = html,
            epubPath = "/tmp/demo.epub",
            entryHref = "OEBPS/Text/ch1.xhtml",
            startAnchor = null,
            endAnchor = null,
        )

        assertEquals(3, blocks.size)
        assertEquals("heading", blocks[0].kind)
        assertEquals("center", blocks[0].align)
        assertEquals("第一章 序幕", blocks[0].text)

        val p = blocks[1]
        assertEquals("paragraph", p.kind)
        assertEquals("这是 加粗斜体 与 下划线 以及 inline() 测试。", p.text)

        val boldSpan = p.inlineSpans.firstOrNull { it.kind == InlineStyleKind.BOLD }
        assertNotNull(boldSpan)
        assertEquals("加粗斜体", p.text.substring(boldSpan!!.start, boldSpan.end))

        val italicSpan = p.inlineSpans.firstOrNull { it.kind == InlineStyleKind.ITALIC }
        assertNotNull(italicSpan)
        assertEquals("斜体", p.text.substring(italicSpan!!.start, italicSpan.end))

        val underlineSpan = p.inlineSpans.firstOrNull { it.kind == InlineStyleKind.UNDERLINE }
        assertNotNull(underlineSpan)
        assertEquals("下划线", p.text.substring(underlineSpan!!.start, underlineSpan.end))

        val codeSpan = p.inlineSpans.firstOrNull { it.kind == InlineStyleKind.CODE }
        assertNotNull(codeSpan)
        assertEquals("inline()", p.text.substring(codeSpan!!.start, codeSpan.end))

        assertEquals("quote", blocks[2].kind)
        assertEquals("引用段落内容", blocks[2].text)
    }

    @Test
    fun parseHtmlToBlocks_respectsIdAndSyntheticTitleBoundariesWithoutOvershoot() {
        val html = """
            <html><body>
              <h1 id="c1">第一章 起始</h1>
              <p>第一章正文甲。</p>
              <h1>第二章 转折</h1>
              <p>第二章正文乙。</p>
            </body></html>
        """.trimIndent()

        val ch1 = EpubStreamEngine.parseHtmlToBlocks(
            html = html,
            epubPath = "",
            entryHref = "text/part1.xhtml",
            startAnchor = "c1",
            endAnchor = "@title:第二章 转折",
        )
        assertEquals(listOf("第一章 起始", "第一章正文甲。"), ch1.map { it.text })

        val ch2 = EpubStreamEngine.parseHtmlToBlocks(
            html = html,
            epubPath = "",
            entryHref = "text/part1.xhtml",
            startAnchor = "@title:第二章 转折",
            endAnchor = null,
        )
        assertEquals(listOf("第二章 转折", "第二章正文乙。"), ch2.map { it.text })
    }

    @Test
    fun importEpubAndReadImageBytes_roundTripHandlesEncodedPathsAndMultiChapterSpine() {
        val tempRoot = Files.createTempDirectory("squartor_epub_test").toFile()
        try {
            val epubFile = File(tempRoot, "sample.epub")
            val fakePngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

            ZipOutputStream(epubFile.outputStream()).use { zos ->
                fun putText(name: String, content: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                putText(
                    "META-INF/container.xml",
                    """
                    <?xml version="1.0"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles>
                        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                    """.trimIndent()
                )
                putText(
                    "OEBPS/content.opf",
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>测试书目</dc:title>
                        <dc:creator>测试作者</dc:creator>
                      </metadata>
                      <manifest>
                        <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                        <item id="s1" href="Text/combined.xhtml" media-type="application/xhtml+xml"/>
                        <item id="img1" href="Images/illu 01.png" media-type="image/png"/>
                      </manifest>
                      <spine toc="ncx">
                        <itemref idref="s1"/>
                      </spine>
                    </package>
                    """.trimIndent()
                )
                putText(
                    "OEBPS/toc.ncx",
                    """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
                      <navMap>
                        <navPoint id="n1" playOrder="1">
                          <navLabel><text>第一章 晨光</text></navLabel>
                          <content src="Text/combined.xhtml"/>
                        </navPoint>
                        <navPoint id="n2" playOrder="2">
                          <navLabel><text>第二章 暮色</text></navLabel>
                          <content src="Text/combined.xhtml"/>
                        </navPoint>
                      </navMap>
                    </ncx>
                    """.trimIndent()
                )
                putText(
                    "OEBPS/Text/combined.xhtml",
                    """
                    <html xmlns="http://www.w3.org/1999/xhtml"><body>
                      <h1>第一章 晨光</h1>
                      <p>第一段文字。</p>
                      <p><img src="../Images/illu%2001.png#view"/></p>
                      <h1>第二章 暮色</h1>
                      <p>第二段文字。</p>
                    </body></html>
                    """.trimIndent()
                )
                zos.putNextEntry(ZipEntry("OEBPS/Images/illu 01.png"))
                zos.write(fakePngBytes)
                zos.closeEntry()
            }

            val bookDir = File(tempRoot, "book_out")
            val book = EpubStreamEngine.importEpub(epubFile, bookDir, "test-id")
            assertEquals(2, book.chapters.size)

            val ch1Blocks = EpubStreamEngine.readChapterBlocks(book.chapters[0], book.sourcePath)
            assertTrue(ch1Blocks.none { it.text.contains("第二段文字") })
            val imgBlock = ch1Blocks.firstOrNull { it.kind == "image" }
            assertNotNull(imgBlock)

            val loadedBytes = EpubStreamEngine.readEpubImageBytes(imgBlock!!.imageSrc!!)
            assertNotNull(loadedBytes)
            assertEquals(fakePngBytes.toList(), loadedBytes!!.toList())

            val ch2Blocks = EpubStreamEngine.readChapterBlocks(book.chapters[1], book.sourcePath)
            assertTrue(ch2Blocks.any { it.text.contains("第二段文字") })
            assertTrue(ch2Blocks.none { it.text.contains("第一段文字") })
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun zipIndexCache_preservesBoundaryMatchingAndRefreshesWhenEpubChanges() {
        val tempRoot = Files.createTempDirectory("squartor_epub_cache_test").toFile()
        try {
            val epubFile = File(tempRoot, "cached.epub")
            val imgA = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
            val imgB = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 9, 8, 7, 6, 5, 4)

            fun writeSampleEpub(bodyText: String, imageBytes: ByteArray) {
                ZipOutputStream(epubFile.outputStream()).use { zos ->
                    fun putText(name: String, content: String) {
                        zos.putNextEntry(ZipEntry(name))
                        zos.write(content.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                    }
                    putText("OEBPS/Text/ch1.xhtml", "<html><body><p>$bodyText</p></body></html>")
                    zos.putNextEntry(ZipEntry("OEBPS/Images/my_cover.png"))
                    zos.write(imageBytes)
                    zos.closeEntry()
                }
            }

            writeSampleEpub("初始章节文本", imgA)

            // Repeated hits should return identical blocks & image bytes, while preserving segment boundary checks
            repeat(3) {
                val blocks = EpubStreamEngine.readChapterBlocks(epubFile.absolutePath, "OEBPS/Text/ch1.xhtml")
                assertEquals(listOf("初始章节文本"), blocks.map { it.text })
                assertEquals(
                    imgA.toList(),
                    EpubStreamEngine.readEpubImageBytes("sq-epub://${epubFile.absolutePath}?entry=Images/my_cover.png")?.toList(),
                )
                assertNull(
                    EpubStreamEngine.readEpubImageBytes("sq-epub://${epubFile.absolutePath}?entry=cover.png"),
                )
            }

            // Overwrite same path with distinct size & modified time so cached ZipIndex refreshes cleanly
            writeSampleEpub("更新后的扩展章节文本内容", imgB)
            epubFile.setLastModified(System.currentTimeMillis() + 5000L)

            val updatedBlocks = EpubStreamEngine.readChapterBlocks(epubFile.absolutePath, "OEBPS/Text/ch1.xhtml")
            assertEquals(listOf("更新后的扩展章节文本内容"), updatedBlocks.map { it.text })
            assertEquals(
                imgB.toList(),
                EpubStreamEngine.readEpubImageBytes("sq-epub://${epubFile.absolutePath}?entry=OEBPS/Images/my_cover.png")?.toList(),
            )
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun clearCache_evictsZipIndexEvenWhenFileMetadataUnchanged() {
        val tempRoot = Files.createTempDirectory("epub-clear-cache-test").toFile()
        try {
            val epubFile = File(tempRoot, "same-meta.epub")
            fun writeArchive(text: String) {
                ZipOutputStream(epubFile.outputStream()).use { zos ->
                    zos.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
                    zos.write("<html><body><p>$text</p></body></html>".toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            }

            // Use equal-length ASCII/UTF-8 strings and pin lastModified so only zipIndexCache eviction can expose the rewrite
            writeArchive("AlphaChapterText")
            val fixedMtime = 1_700_000_000_000L
            epubFile.setLastModified(fixedMtime)

            val first = EpubStreamEngine.readChapterBlocks(epubFile.absolutePath, "OEBPS/ch1.xhtml")
            assertEquals(listOf("AlphaChapterText"), first.map { it.text })

            EpubStreamEngine.clearCache()

            writeArchive("BravoChapterText")
            epubFile.setLastModified(fixedMtime)

            val second = EpubStreamEngine.readChapterBlocks(epubFile.absolutePath, "OEBPS/ch1.xhtml")
            assertEquals(listOf("BravoChapterText"), second.map { it.text })
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun readChapterBlocks_extractsExternalCssBackgroundImagesAlongWithText() {
        val tempRoot = Files.createTempDirectory("epub-css-bg-image-test").toFile()
        try {
            val epubFile = File(tempRoot, "fixed-layout-bg.epub")
            val imgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
            ZipOutputStream(epubFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("OEBPS/Styles/content.css"))
                zos.write(
                    """
                    @font-face { font-family: TestFont; src: url(../Fonts/test.ttf); }
                    div.image_background_00051 {
                        background-image: url("../Images/Page_00051.jpg");
                        background-size: 1441px 1757px;
                        background-repeat: no-repeat;
                    }
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/Text/page_p51.xhtml"))
                zos.write(
                    """
                    <html xmlns="http://www.w3.org/1999/xhtml">
                    <head><link href="../Styles/content.css" rel="stylesheet" type="text/css"/></head>
                    <body>
                      <div class="_idGenObjectAttribute-1 _idGenObjectAttribute-2 image_background_00051"/>
                      <div id="page_contenant"><p>L'annonce désoriente.</p></div>
                    </body>
                    </html>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/Images/Page_00051.jpg"))
                zos.write(imgBytes)
                zos.closeEntry()
            }

            val blocks = EpubStreamEngine.readChapterBlocks(epubFile.absolutePath, "OEBPS/Text/page_p51.xhtml")
            val imageBlock = blocks.firstOrNull { it.kind == "image" }
            assertTrue("Expected external CSS background-image to be emitted as an image block", imageBlock != null)
            assertTrue(
                "Expected resolved image URI to point to OEBPS/Images/Page_00051.jpg, got ${imageBlock!!.imageSrc}",
                imageBlock.imageSrc?.contains("Page_00051.jpg") == true,
            )
            assertEquals(
                imgBytes.toList(),
                EpubStreamEngine.readEpubImageBytes(imageBlock.imageSrc!!)?.toList(),
            )
            assertTrue(
                "Expected page text to remain alongside background image",
                blocks.any { it.kind == "paragraph" && it.text.contains("L'annonce") },
            )
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun inspectFixedLayout_detectsPrePaginatedGraphicBookAndReadsResources() {
        val tempRoot = Files.createTempDirectory("epub-fxl-detect-test").toFile()
        try {
            val epubFile = File(tempRoot, "art-therapy-fxl.epub")
            val imgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
            ZipOutputStream(epubFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/container.xml"))
                zos.write(
                    """
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
                zos.write(
                    """
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Mon guide d'art-thérapie</dc:title>
                        <meta property="rendition:layout">pre-paginated</meta>
                        <meta name="fixed-layout" content="true"/>
                      </metadata>
                      <manifest>
                        <item id="p1" href="Text/page_p1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="p2" href="Text/page_p2.xhtml" media-type="application/xhtml+xml"/>
                        <item id="css" href="Styles/content.css" media-type="text/css"/>
                        <item id="img1" href="Images/Page_00001.jpg" media-type="image/jpeg"/>
                      </manifest>
                      <spine page-progression-direction="ltr">
                        <itemref idref="p1"/>
                        <itemref idref="p2"/>
                      </spine>
                    </package>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                for (i in 1..2) {
                    zos.putNextEntry(ZipEntry("OEBPS/Text/page_p$i.xhtml"))
                    zos.write(
                        """
                        <html xmlns="http://www.w3.org/1999/xhtml">
                        <head><meta content="width=1441,height=1757" name="viewport"/><link href="../Styles/content.css" rel="stylesheet"/></head>
                        <body><div class="image_background_0000$i"/><p>Fantaisie de la main consignes page $i parcours créatif.</p></body>
                        </html>
                        """.trimIndent().toByteArray(Charsets.UTF_8),
                    )
                    zos.closeEntry()
                }
                zos.putNextEntry(ZipEntry("OEBPS/Styles/content.css"))
                zos.write("body{width:1441px;height:1757px;}".toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/Images/Page_00001.jpg"))
                zos.write(imgBytes)
                zos.closeEntry()
            }

            EpubStreamEngine.clearCache()
            val meta = EpubStreamEngine.inspectFixedLayout(epubFile.absolutePath)
            assertTrue("Expected pre-paginated graphic EPUB to be detected as fixed-layout", meta?.isFixedLayout == true)
            assertEquals(listOf("OEBPS/Text/page_p1.xhtml", "OEBPS/Text/page_p2.xhtml"), meta?.spineEntryHrefs)
            assertEquals(1441, meta?.defaultViewportWidth)
            assertEquals(1757, meta?.defaultViewportHeight)
            assertEquals(imgBytes.toList(), EpubStreamEngine.readEpubEntryBytes(epubFile.absolutePath, "OEBPS/Images/Page_00001.jpg")?.toList())
            assertEquals("application/xhtml+xml", EpubStreamEngine.resolveEpubResourceMimeType("OEBPS/Text/page_p1.xhtml"))
            assertEquals("font/ttf", EpubStreamEngine.resolveEpubResourceMimeType("OEBPS/Fonts/MPSTXJ.ttf"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun inspectFixedLayout_keepsPureImageMangaOnNativeEngine() {
        val tempRoot = Files.createTempDirectory("epub-fxl-manga-test").toFile()
        try {
            val epubFile = File(tempRoot, "pure-manga.epub")
            ZipOutputStream(epubFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/container.xml"))
                zos.write(
                    """
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                    </container>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
                zos.write(
                    """
                    <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                      <metadata><meta property="rendition:layout">pre-paginated</meta></metadata>
                      <manifest>
                        <item id="p1" href="xhtml/p1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="p2" href="xhtml/p2.xhtml" media-type="application/xhtml+xml"/>
                      </manifest>
                      <spine page-progression-direction="rtl">
                        <itemref idref="p1"/>
                        <itemref idref="p2"/>
                      </spine>
                    </package>
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                for (i in 1..2) {
                    zos.putNextEntry(ZipEntry("OEBPS/xhtml/p$i.xhtml"))
                    zos.write(
                        """<html xmlns="http://www.w3.org/1999/xhtml"><body><svg><image href="../img/$i.jpg"/></svg></body></html>""".toByteArray(Charsets.UTF_8),
                    )
                    zos.closeEntry()
                }
            }

            EpubStreamEngine.clearCache()
            val meta = EpubStreamEngine.inspectFixedLayout(epubFile.absolutePath)
            assertTrue("Pure-image manga must remain on native 144Hz manga engine", meta?.isFixedLayout == false)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun fixedLayoutChapterMapper_andFitMarkupInjection_workAccurately() {
        val spine = (1..20).map { "OEBPS/Text/page_p$it.xhtml" }
        val chapters = listOf(
            com.squartor.reader.model.ReaderChapter(title = "Cover", href = "OEBPS/Text/page_p1.xhtml", filePath = ""),
            com.squartor.reader.model.ReaderChapter(title = "Ch 1", href = "OEBPS/Text/page_p5.xhtml", filePath = ""),
            com.squartor.reader.model.ReaderChapter(title = "Ch 2", href = "OEBPS/Text/page_p12.xhtml", filePath = ""),
        )
        val mapper = com.squartor.reader.ui.reader.FixedLayoutChapterMapper(chapters, spine)
        assertEquals(4, mapper.mapChapterToSpine(1, 0))
        assertEquals(6, mapper.mapChapterToSpine(1, 2))
        assertEquals(Triple(1, 2, 7), mapper.mapSpineToChapterAndPage(6))
        assertEquals(Triple(2, 0, 9), mapper.mapSpineToChapterAndPage(11))

        val xhtml = """<html xmlns="http://www.w3.org/1999/xhtml"><head><meta content="width=1441,height=1757" name="viewport"/></head><body><div class="bg"/></body></html>"""
        val injected = com.squartor.reader.ui.reader.injectFixedLayoutFitMarkup(xhtml, 1441, 1757, isXhtml = true)
        assertTrue(injected.contains("width=device-width"))
        assertTrue(injected.contains("var pw=1441,ph=1757;"))
        assertTrue(injected.contains("<![CDATA["))
    }

    @Test
    fun fixedLayoutDiskCacheAndSynthetic12PageArtbook_workEndToEnd() {
        val tempRoot = Files.createTempDirectory("epub-fxl-artbook-e2e").toFile()
        try {
            // 1. Verify persistent disk page cache keying determinism and isolation
            val cacheDir = File(tempRoot, "cache")
            val f1 = com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.diskPageFile(cacheDir, "/books/a.epub", 1080, 0)
            val f1Again = com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.diskPageFile(cacheDir, "/books/a.epub", 1080, 0)
            val f2 = com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.diskPageFile(cacheDir, "/books/a.epub", 1080, 1)
            val fOtherW = com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.diskPageFile(cacheDir, "/books/a.epub", 720, 0)
            val fOtherBook = com.squartor.reader.ui.reader.FixedLayoutPageBitmapCache.diskPageFile(cacheDir, "/books/b.epub", 1080, 0)
            assertEquals(f1.absolutePath, f1Again.absolutePath)
            assertTrue(f1.absolutePath.contains("fxl_pages"))
            assertTrue(f1.absolutePath != f2.absolutePath)
            assertTrue(f1.absolutePath != fOtherW.absolutePath)
            assertTrue(f1.absolutePath != fOtherBook.absolutePath)

            // 2. Verify CurlPageGeometry computes valid 2D curl points for FXL/PDF viewport
            val curlPts = com.squartor.reader.ui.reader.CurlPageGeometry.compute(
                width = 1080f,
                height = 2400f,
                touchX = 640f,
                touchY = 1800f,
                cornerY = 2400f,
                spineReleaseFraction = 0f,
            )
            assertTrue("Expected valid CurlPageGeometry for mid-turn drag", curlPts != null)

            // 3. Build a 12-page synthetic FXL EPUB (pure-image cover + 11 XHTML/CSS spreads)
            val epubFile = File(tempRoot, "artbook_12p.epub")
            val manifestSb = StringBuilder()
            val spineSb = StringBuilder()
            for (i in 0..11) {
                manifestSb.append("""<item id="p$i" href="pages/page_$i.xhtml" media-type="application/xhtml+xml"/>""")
                spineSb.append("""<itemref idref="p$i"/>""")
            }
            ZipOutputStream(epubFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("META-INF/container.xml"))
                zos.write(
                    """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
                        .toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
                zos.write(
                    """<package xmlns="http://www.idpf.org/2007/opf" version="3.0"><metadata><meta property="rendition:layout">pre-paginated</meta></metadata><manifest>$manifestSb</manifest><spine>$spineSb</spine></package>"""
                        .toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                // Page 0: pure-image cover
                zos.putNextEntry(ZipEntry("OEBPS/pages/page_0.xhtml"))
                zos.write(
                    """<html xmlns="http://www.w3.org/1999/xhtml"><head><meta name="viewport" content="width=1080, height=1520"/></head><body><img src="../images/cover.jpg"/></body></html>"""
                        .toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                // Pages 1..11: graphic XHTML spreads with multi-column typography
                for (i in 1..11) {
                    zos.putNextEntry(ZipEntry("OEBPS/pages/page_$i.xhtml"))
                    zos.write(
                        """<html xmlns="http://www.w3.org/1999/xhtml"><head><meta name="viewport" content="width=1080, height=1520"/></head><body><h1>Plate $i</h1><p>Fixed layout studio artbook spread number $i verifying viewport detection and disk caching.</p></body></html>"""
                            .toByteArray(Charsets.UTF_8),
                    )
                    zos.closeEntry()
                }
            }

            EpubStreamEngine.clearCache()
            val meta = EpubStreamEngine.inspectFixedLayout(epubFile.absolutePath)
            assertTrue("Expected 12-page artbook to detect as fixed-layout", meta?.isFixedLayout == true)
            assertEquals(12, meta?.spineEntryHrefs?.size)
            assertEquals(1080, meta?.defaultViewportWidth)
            assertEquals(1520, meta?.defaultViewportHeight)
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
