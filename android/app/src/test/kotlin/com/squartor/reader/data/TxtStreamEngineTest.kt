package com.squartor.reader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files

class TxtStreamEngineTest {

    @Test
    fun isChapterHeading_matchesValidChineseAndEnglishHeadings() {
        val validHeadings = listOf(
            "第一章 风起云涌",
            "  ☆、第一百零八章 破阵！",
            "第一卷 潜龙在渊 第二章 夜雨",
            "【第三章 归途】",
            "第12章 未完的旅途……",
            "第006章厕所中的手",
            "第007章身后的脚步",
            "第008章奇怪的树",
            "Chapter 12: The Glass Tower",
            "Part II - Awakening",
            "Section 4",
            "楔子",
            "番外二 春日宴",
        )
        for (heading in validHeadings) {
            assertTrue("Expected heading match for: $heading", TxtStreamEngine.isChapterHeading(heading))
        }
    }

    @Test
    fun isChapterHeading_rejectsMidSentenceProseAndDialogueFalsePositives() {
        val proseLines = listOf(
            "他在第三章里提到了这件事。",
            "“第一章我已经看完了，”她轻声说道。",
            "「第二卷的线索就在这里。」",
            "第三章写得真好，让人回味无穷。",
            "今天是第一集开播的日子，大家都守在屏幕前。",
            "QQ群：123456789",
            "作者：某某",
            "12:30",
        )
        for (line in proseLines) {
            assertFalse("Expected non-heading for prose: $line", TxtStreamEngine.isChapterHeading(line))
        }
    }

    @Test
    fun parseChaptersAndReadText_handlesUtf8AndGb18030WithoutFalseSplits() {
        val tempDir = Files.createTempDirectory("squartor_txt_test").toFile()
        try {
            val content = """
                楔子
                夜色如水，他在第三章里提到了这件事。
                “第一章我已经看完了，”她说道。

                第一章 初遇
                少年推开木门，风雪扑面而来。

                第二章 远行
                晨光熹微，马车驶出城门。
            """.trimIndent()

            val utf8File = File(tempDir, "utf8_novel.txt")
            utf8File.writeText(content, Charsets.UTF_8)

            val (utf8Chapters, totalWords) = TxtStreamEngine.parseChaptersWithWordCount(utf8File, "测试小说")
            assertEquals(3, utf8Chapters.size)
            assertEquals("楔子", utf8Chapters[0].title)
            assertEquals("第一章 初遇", utf8Chapters[1].title)
            assertEquals("第二章 远行", utf8Chapters[2].title)
            assertTrue(totalWords > 20)

            val prologueText = TxtStreamEngine.readChapterText(utf8Chapters[0], utf8File.absolutePath)
            assertTrue(prologueText.contains("他在第三章里提到了这件事"))
            assertTrue(prologueText.contains("第一章我已经看完了"))

            val gbCharset = Charset.forName("GB18030")
            val gbFile = File(tempDir, "gb_novel.txt")
            gbFile.writeBytes(content.toByteArray(gbCharset))

            val (gbChapters, _) = TxtStreamEngine.parseChaptersWithWordCount(gbFile, "GB小说")
            assertEquals(3, gbChapters.size)
            val ch2Text = TxtStreamEngine.readChapterText(gbChapters[2], gbFile.absolutePath)
            assertTrue(ch2Text.contains("马车驶出城门"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun parseChapters_stripsLeadingTableOfContentsEmptyHeadingsAndKeepsRealBody() {
        val tempDir = Files.createTempDirectory("squartor_txt_toc_test").toFile()
        try {
            val content = """
                书名：测试惊悚小说
                作者：某作者

                目录
                第001章深夜来电
                第002章空荡走廊
                第006章厕所中的手
                第007章身后的脚步
                第008章奇怪的树

                第001章深夜来电
                铃声在凌晨两点突然响起，屋内一片漆黑。

                第002章空荡走廊
                灯光闪烁了一下，尽头的门缓缓打开。

                第006章厕所中的手
                水龙头滴答作响，镜子里多出一道模糊的影子。

                第007章身后的脚步
                走廊里传来由远及近的脚步声，每一步都踩在心口上。

                第008章奇怪的树
                院子中央那棵老槐树在无风的夜里轻轻晃动。
            """.trimIndent()

            val file = File(tempDir, "toc_novel.txt")
            file.writeText(content, Charsets.UTF_8)

            val (chapters, totalWords) = TxtStreamEngine.parseChaptersWithWordCount(file, "测试惊悚小说")
            // 1 preface ("正文") + 5 real body chapters = 6 (NOT 11 with 5 empty TOC chapters!)
            assertEquals(6, chapters.size)
            assertEquals("第006章厕所中的手", chapters[3].title)
            assertEquals("第007章身后的脚步", chapters[4].title)
            assertEquals("第008章奇怪的树", chapters[5].title)
            assertTrue(totalWords > 80)

            val ch6Body = TxtStreamEngine.readChapterText(chapters[3], file.absolutePath)
            assertTrue("Expected real body for ch6, got: $ch6Body", ch6Body.contains("水龙头滴答作响"))
            val ch7Body = TxtStreamEngine.readChapterText(chapters[4], file.absolutePath)
            assertTrue("Expected real body for ch7, got: $ch7Body", ch7Body.contains("由远及近的脚步声"))
            val ch8Body = TxtStreamEngine.readChapterText(chapters[5], file.absolutePath)
            assertTrue("Expected real body for ch8, got: $ch8Body", ch8Body.contains("老槐树"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun parseAndReadTxt_handlesHashInFilenameAndCrOnlyLineEndingsAndManagedFallback() {
        val tempDir = Files.createTempDirectory("squartor_txt_hash_cr_test").toFile()
        try {
            val content = "第006章厕所中的手\r这是第六章的真实正文内容。\r第007章身后的脚步\r这是第七章的真实正文内容。"
            val hashFile = File(tempDir, "恐怖屋#精校版.txt")
            hashFile.writeText(content, Charsets.UTF_8)

            val (chapters, _) = TxtStreamEngine.parseChaptersWithWordCount(hashFile, "恐怖屋")
            assertEquals(2, chapters.size)
            assertEquals("第006章厕所中的手", chapters[0].title)
            assertEquals("第007章身后的脚步", chapters[1].title)

            val body0 = TxtStreamEngine.readChapterText(chapters[0], hashFile.absolutePath)
            val body1 = TxtStreamEngine.readChapterText(chapters[1], hashFile.absolutePath)
            assertTrue("Expected body0 with # filename, got: $body0", body0.contains("第六章的真实正文内容"))
            assertTrue("Expected body1 with # filename, got: $body1", body1.contains("第七章的真实正文内容"))

            // Fallback to bookDir/book.txt when stale sourcePath/URI is unreadable
            val bookDir = File(tempDir, "managed_book").apply { mkdirs() }
            hashFile.copyTo(File(bookDir, "book.txt"), overwrite = true)
            val staleChapter = chapters[1].copy(filePath = "sq-txt:///nonexistent/path/missing.txt#1")
            val recovered = TxtStreamEngine.readChapterText(
                chapter = staleChapter,
                fallbackTxtPath = "/nonexistent/path/missing.txt",
                fallbackBookDir = bookDir.absolutePath,
            )
            assertTrue("Expected recovery from bookDir/book.txt, got: $recovered", recovered.contains("第七章的真实正文内容"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
