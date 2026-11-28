package com.squartor.reader.data

import android.app.Application
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CharacterNote
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReaderDictionaryEngineTest {

    @Test
    fun lookup_supportsExactShortWordAndUnknownShortWordWithBookContext() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val tempRoot = Files.createTempDirectory("dict_exact_short_test").toFile()
        try {
            val txtFile = File(tempRoot, "story.txt").apply {
                writeText(
                    "第一章 仓库\n体育仓库的门关上的声响回荡着。\n夜空中的星辰闪烁，体育仓库再次恢复安静。",
                    Charsets.UTF_8,
                )
            }
            val book = TxtStreamEngine.importTxt(
                sourceFile = txtFile,
                bookDir = File(tempRoot, "book"),
                id = "dict-short-1",
                storageMode = BookStorageMode.LINKED_URI,
            )

            // Exact hit in built-in lexicon returns crisp direct definition (no fallback prefix)
            val exact = ReaderDictionaryEngine.lookup(app, book, "「星辰」", emptyList())
            assertEquals("星辰", exact.word)
            assertNotNull(exact.builtInDefinition)
            assertFalse(exact.builtInDefinition!!.startsWith("【"))
            assertEquals(1, exact.bookContext?.occurrenceCount)

            // Unknown short word (<= 4 chars) stays null for definition, while preserving book occurrences
            val shortUnknown = ReaderDictionaryEngine.lookup(app, book, "体育仓库", emptyList())
            assertEquals("体育仓库", shortUnknown.word)
            assertNull(shortUnknown.builtInDefinition)
            assertEquals(2, shortUnknown.bookContext?.occurrenceCount)
        } finally {
            BookSearchAndGalleryEngine.clearCache()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun lookup_longSentenceFallsBackToUpToThreeDeduplicatedKeywordsAndKeepsBookOccurrences() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val tempRoot = Files.createTempDirectory("dict_sentence_fallback_test").toFile()
        try {
            val sentence = "夜幕下的星辰与青梅竹马仿佛似曾相识，又像重逢前的星辰。"
            val txtFile = File(tempRoot, "novel.txt").apply {
                writeText(
                    "第一章 相逢\n$sentence\n第二章 余韵\n众人仰望星辰。",
                    Charsets.UTF_8,
                )
            }
            val book = TxtStreamEngine.importTxt(
                sourceFile = txtFile,
                bookDir = File(tempRoot, "book"),
                id = "dict-sentence-1",
                storageMode = BookStorageMode.LINKED_URI,
            )

            val res = ReaderDictionaryEngine.lookup(app, book, sentence, emptyList())
            val def = res.builtInDefinition
            assertNotNull(def)
            val lines = def!!.lines().filter { it.isNotBlank() }
            // Max 3 deduplicated 2-4 char sub-words: 星辰, 青梅竹马, 似曾相识 (重逢 capped out, second 星辰 deduped)
            assertEquals(3, lines.size)
            assertTrue(lines[0].startsWith("【星辰】"))
            assertTrue(lines[1].startsWith("【青梅竹马】"))
            assertTrue(lines[2].startsWith("【似曾相识】"))
            assertEquals(1, res.bookContext?.occurrenceCount)
            assertEquals(0, res.bookContext?.firstChapterIndex)

            // Duplicate keyword within a long sentence appears only once
            val dupSentence = "在静谧的夜色里，星辰映照星辰。"
            val dupRes = ReaderDictionaryEngine.lookup(app, book, dupSentence, emptyList())
            val dupLines = dupRes.builtInDefinition!!.lines().filter { it.isNotBlank() }
            assertEquals(2, dupLines.size)
            assertTrue(dupLines.any { it.startsWith("【静谧】") })
            assertEquals(1, dupLines.count { it.startsWith("【星辰】") })
        } finally {
            BookSearchAndGalleryEngine.clearCache()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun lookup_matchesCharacterNoteOnLongSentenceAndRespectsProvider() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val tempRoot = Files.createTempDirectory("dict_char_provider_test").toFile()
        try {
            val txtFile = File(tempRoot, "chars.txt").apply {
                writeText("第一章 登场\n温水和彦推开了文艺部大门。", Charsets.UTF_8)
            }
            val book = TxtStreamEngine.importTxt(
                sourceFile = txtFile,
                bookDir = File(tempRoot, "book"),
                id = "dict-char-1",
                storageMode = BookStorageMode.LINKED_URI,
            )
            val notes = listOf(
                CharacterNote(
                    id = "c-1",
                    bookId = book.id,
                    name = "温水和彦",
                    note = "文艺部男主角",
                ),
            )
            val res = ReaderDictionaryEngine.lookup(app, book, "温水和彦推开了大门", notes)
            assertEquals("温水和彦", res.characterNote?.name)
            assertEquals("文艺部男主角", res.characterNote?.note)
        } finally {
            BookSearchAndGalleryEngine.clearCache()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun ttsSplitSentences_maintainsStrictMonotonicOffsetsAndHandlesBoundaries() {
        assertTrue(ReaderTtsController.splitSentences("   \n\t  ").isEmpty())

        val decimalText = "圆周率约为3.14，温度是36.5度！下一句「带引号？」\n最后一句。"
        val spans = ReaderTtsController.splitSentences(decimalText, baseOffset = 100)
        assertEquals(3, spans.size)
        assertEquals("圆周率约为3.14，温度是36.5度！", spans[0].text)
        assertEquals("下一句「带引号？」", spans[1].text)
        assertEquals("最后一句。", spans[2].text)

        var prevEnd = 100
        for (span in spans) {
            assertTrue(span.startOffset >= prevEnd)
            assertTrue(span.endOffset > span.startOffset)
            assertEquals(span.text, decimalText.substring(span.startOffset - 100, span.endOffset - 100))
            prevEnd = span.endOffset
        }

        // Long clause > 180 chars splits gracefully at comma without dropping offsets
        val longClause = buildString {
            repeat(20) { append("微风轻拂着树梢的绿叶，") }
            append("直到黄昏降临。")
        }
        val longSpans = ReaderTtsController.splitSentences(longClause)
        assertTrue(longSpans.size >= 2)
        for (i in 1 until longSpans.size) {
            assertTrue(longSpans[i].startOffset >= longSpans[i - 1].endOffset)
        }
        assertTrue(longSpans.all { it.text == longClause.substring(it.startOffset, it.endOffset) })
    }
}
