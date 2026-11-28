package com.squartor.reader.data

import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderBlockItem
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EpubFootnoteParsingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseHtmlToBlocks_extractsEpub3NoterefAndStripsAsideBody() {
        val html = """
            <html>
              <body>
                <p>这是包含概念「量子纠缠」<a epub:type="noteref" href="#fn1">1</a>的句子。</p>
                <aside epub:type="footnote" id="fn1">
                  <p>量子力学中多个粒子相互关联的现象。<a href="#top" class="backlink">↩</a></p>
                </aside>
              </body>
            </html>
        """.trimIndent()

        val blocks = EpubStreamEngine.parseHtmlToBlocks(
            html = html,
            epubPath = "",
            entryHref = "Text/ch1.xhtml",
            startAnchor = null,
            endAnchor = null,
        )

        assertEquals(1, blocks.size)
        val bodyBlock = blocks.first()
        assertFalse(bodyBlock.text.contains("多个粒子"))
        assertTrue(bodyBlock.text.contains("1"))
        val fnSpans = bodyBlock.inlineSpans.filter { it.kind == InlineStyleKind.FOOTNOTE_REF }
        assertEquals(1, fnSpans.size)
        assertEquals("1", fnSpans[0].noteLabel)
        assertEquals("量子力学中多个粒子相互关联的现象。", fnSpans[0].noteContent)
    }

    @Test
    fun parseHtmlToBlocks_extractsDuokanFootnoteAndPreservesDistinctMultiRefs() {
        val html = """
            <html>
              <body>
                <p>名词甲<sup><a class="duokan-footnote" href="#note1"><img src="note.png" alt="注"/></a></sup>与名词乙<sup><a class="duokan-footnote" href="#note2">2</a></sup>。</p>
                <aside class="duokan-footnote-content" id="note1">关于名词甲的详细释义。</aside>
                <aside class="duokan-footnote-content" id="note2">关于名词乙的详细释义。</aside>
              </body>
            </html>
        """.trimIndent()

        val blocks = EpubStreamEngine.parseHtmlToBlocks(
            html = html,
            epubPath = "",
            entryHref = "Text/ch1.xhtml",
            startAnchor = null,
            endAnchor = null,
        )

        assertEquals(1, blocks.size)
        val fnSpans = blocks[0].inlineSpans.filter { it.kind == InlineStyleKind.FOOTNOTE_REF }
        assertEquals(2, fnSpans.size)
        assertEquals("注", fnSpans[0].noteLabel)
        assertEquals("关于名词甲的详细释义。", fnSpans[0].noteContent)
        assertEquals("2", fnSpans[1].noteLabel)
        assertEquals("关于名词乙的详细释义。", fnSpans[1].noteContent)
    }

    @Test
    fun readChapterBlocks_resolvesCrossFileEpubFootnotes() {
        val epubFile = File(tempFolder.root, "cross_notes.epub")
        ZipOutputStream(epubFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("OEBPS/Text/ch1.xhtml"))
            zip.write(
                """
                <html><body>
                  <p>跨文件注释测试<sup><a epub:type="noteref" href="notes.xhtml#fn_a">1</a></sup>结尾。</p>
                </body></html>
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/Text/notes.xhtml"))
            zip.write(
                """
                <html><body>
                  <aside epub:type="footnote" id="fn_a">这是来自独立注释文件的解释文本。</aside>
                </body></html>
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()
        }

        val blocks = EpubStreamEngine.readChapterBlocks(
            epubPath = epubFile.absolutePath,
            entryHref = "OEBPS/Text/ch1.xhtml",
        )
        assertEquals(1, blocks.size)
        val fnSpans = blocks[0].inlineSpans.filter { it.kind == InlineStyleKind.FOOTNOTE_REF }
        assertEquals(1, fnSpans.size)
        assertEquals("这是来自独立注释文件的解释文本。", fnSpans[0].noteContent)
    }

    @Test
    fun paginateChapter_recordsInteractiveFootnoteHitRects() {
        val context = RuntimeEnvironment.getApplication()
        val raw = "　　这是一个用于测试排版和点击热区的示例段落①，其中包含中文排版避头尾与脚注徽章的坐标计算校验。"
        val markerIdx = raw.indexOf("①")
        val blocks = listOf(
            ReaderBlockItem(
                kind = "paragraph",
                text = raw,
                inlineSpans = listOf(
                    InlineStyleSpan(
                        start = markerIdx,
                        end = markerIdx + 1,
                        kind = InlineStyleKind.FOOTNOTE_REF,
                        noteLabel = "①",
                        noteContent = "脚注命中热区测试内容",
                    ),
                ),
            ),
        )

        val pages = NativeStaticLayoutPager.paginateChapter(
            context = context,
            chapterIndex = 0,
            chapterTitle = "测试章节",
            blocks = blocks,
            style = ReadingStyle(),
            contentWidthPx = 900,
            contentHeightPx = 1600,
            density = 3f,
        )

        assertTrue(pages.isNotEmpty())
        val hits = pages.first().elements
            .filterIsInstance<PageElement.TextSlice>()
            .flatMap { it.footnotes }
        assertEquals(1, hits.size)
        val hit = hits.first()
        assertEquals("1", hit.label)
        assertEquals("脚注命中热区测试内容", hit.content)
        assertTrue("Expected positive badge width", hit.right > hit.left)
        assertTrue("Expected positive badge height", hit.bottom > hit.top)
    }

    @Test
    fun readChapterBlocks_parsesExternalAndInlineCssColorsAlignAndNoIndent() {
        val epubFile = File(tempFolder.root, "styled_book.epub")
        ZipOutputStream(epubFile.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("OEBPS/Styles/main.css"))
            zip.write(
                """
                .book-title { text-align: center; text-indent: 0; color: #D4AF37; }
                .book-title .subtitle { color: cyan; font-style: italic; }
                .section-red { text-align: center; color: crimson; font-size: 1.25em; font-weight: bold; }
                .role-orange { text-align: center; text-indent: 0px; color: rgb(255, 165, 0); }
                .hidden-meta { display: none; }
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("OEBPS/Text/intro.xhtml"))
            zip.write(
                """
                <html>
                  <head>
                    <link rel="stylesheet" type="text/css" href="../Styles/main.css"/>
                  </head>
                  <body>
                    <p class="hidden-meta">不应显示</p>
                    <p class="book-title">《星海纪年》 <span class="subtitle">Star Sea Chronicle</span></p>
                    <h2 class="section-red">人物紹介</h2>
                    <p class="role-orange">男主角</p>
                    <p><font color="#228B22">绿色注释句</font>普通文本。</p>
                  </body>
                </html>
                """.trimIndent().toByteArray(),
            )
            zip.closeEntry()
        }

        val blocks = EpubStreamEngine.readChapterBlocks(
            epubPath = epubFile.absolutePath,
            entryHref = "OEBPS/Text/intro.xhtml",
        )

        assertEquals(4, blocks.size)
        val titleBlock = blocks[0]
        assertEquals("center", titleBlock.align)
        assertTrue(titleBlock.noIndent)
        assertEquals("《星海纪年》 Star Sea Chronicle", titleBlock.text)
        val colorSpans = titleBlock.inlineSpans.filter { it.kind == InlineStyleKind.COLOR }
        assertTrue("Expected gold and cyan color spans", colorSpans.size >= 2)
        val subtitleStart = titleBlock.text.indexOf("Star Sea")
        assertTrue(
            titleBlock.inlineSpans.any {
                it.kind == InlineStyleKind.ITALIC && it.start <= subtitleStart && it.end >= titleBlock.text.length
            },
        )
        assertTrue(
            colorSpans.any {
                it.colorArgb == 0xFF00FFFF.toInt() && it.start <= subtitleStart
            },
        )

        val headingBlock = blocks[1]
        assertEquals("center", headingBlock.align)
        assertTrue(headingBlock.inlineSpans.any { it.kind == InlineStyleKind.COLOR && it.colorArgb == 0xFFDC143C.toInt() })
        assertTrue(headingBlock.inlineSpans.any { it.kind == InlineStyleKind.FONT_SCALE })
        assertTrue(headingBlock.inlineSpans.any { it.kind == InlineStyleKind.BOLD })

        val roleBlock = blocks[2]
        assertEquals("center", roleBlock.align)
        assertTrue(roleBlock.noIndent)
        assertTrue(roleBlock.inlineSpans.any { it.kind == InlineStyleKind.COLOR && it.colorArgb == 0xFFFFA500.toInt() })

        val fontTagBlock = blocks[3]
        assertTrue(fontTagBlock.inlineSpans.any { it.kind == InlineStyleKind.COLOR && it.colorArgb == 0xFF228B22.toInt() })
    }

    @Test
    fun parseHtmlToBlocks_universalThreeTierFootnotesSupportArbitraryMarkersWithoutHijackingChapterLinks() {
        val html = """
            <html>
              <body>
                <p>第一段<a id="ref1" href="#n_custom">[注1]</a>与特殊符号<a id="ref2" href="#fn_star">※</a>以及文本标记<a href="#end_note_3">译注</a>，另有<a href="#ch2">第二章</a>。</p>
                <p id="n_custom">自定义 ID 且带回链的释义。<a href="#ref1">↩</a></p>
                <div class="footnotes"><p id="fn_star">星号脚注释义内容。</p></div>
                <ol id="endnotes"><li id="end_note_3">译者补充说明。</li></ol>
                <h2 id="ch2">第二章 标题</h2>
              </body>
            </html>
        """.trimIndent()

        val blocks = EpubStreamEngine.parseHtmlToBlocks(
            html = html,
            epubPath = "",
            entryHref = "Text/ch1.xhtml",
            startAnchor = null,
            endAnchor = null,
        )

        assertEquals(2, blocks.size)
        val pBlock = blocks[0]
        val fnSpans = pBlock.inlineSpans.filter { it.kind == InlineStyleKind.FOOTNOTE_REF }
        assertEquals(3, fnSpans.size)
        assertEquals("1", fnSpans[0].noteLabel)
        assertEquals("自定义 ID 且带回链的释义。", fnSpans[0].noteContent)
        assertEquals("注", fnSpans[1].noteLabel)
        assertEquals("星号脚注释义内容。", fnSpans[1].noteContent)
        assertEquals("注", fnSpans[2].noteLabel)
        assertEquals("译者补充说明。", fnSpans[2].noteContent)
        assertEquals("第二章 标题", blocks[1].text)
    }

    @Test
    fun adaptEpubColorForPaper_preservesContrastAndIgnoresDefaultBodyInk() {
        assertNull(NativeStaticLayoutPager.adaptEpubColorForPaper(0xFF000000.toInt(), isPaperDark = true))
        assertNull(NativeStaticLayoutPager.adaptEpubColorForPaper(0xFFFFFFFF.toInt(), isPaperDark = false))

        val darkRed = NativeStaticLayoutPager.adaptEpubColorForPaper(0xFF8B0000.toInt(), isPaperDark = true)
        assertNotNull(darkRed)
        val darkRedLuma = (((darkRed!! ushr 16) and 0xFF) * 0.299f +
            ((darkRed ushr 8) and 0xFF) * 0.587f +
            (darkRed and 0xFF) * 0.114f)
        assertTrue("Dark-paper red should be brightened for readability: $darkRedLuma", darkRedLuma > 90f)

        val lightCyan = NativeStaticLayoutPager.adaptEpubColorForPaper(0xFF00FFFF.toInt(), isPaperDark = false)
        assertNotNull(lightCyan)
        val lightCyanLuma = (((lightCyan!! ushr 16) and 0xFF) * 0.299f +
            ((lightCyan ushr 8) and 0xFF) * 0.587f +
            (lightCyan and 0xFF) * 0.114f)
        assertTrue("Light-paper cyan should be darkened for contrast: $lightCyanLuma", lightCyanLuma < 170f)
    }
}
