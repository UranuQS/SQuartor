package com.squartor.reader.data

import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderBlockItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChapterTextProviderAndTtsTest {

    @Test
    fun extractChapterLogicalText_matchesPaginateChapterOffsetsOneToOne() {
        val context = RuntimeEnvironment.getApplication()
        val blocks = listOf(
            ReaderBlockItem(kind = "title", text = "第九章 魔女见习生伊蕾娜"),
            ReaderBlockItem(kind = "paragraph", text = "故事的开端，一定是来自这段对话。"),
            ReaderBlockItem(kind = "image", text = "", imageSrc = "images/p01.jpg"),
            ReaderBlockItem(kind = "paragraph", text = "「恭喜你通过魔术测验，伊蕾娜。」\n「最年轻当上魔女见习生太厉害了。」"),
        )
        val logicalText = NativeStaticLayoutPager.extractChapterLogicalText(
            chapterIndex = 8,
            chapterTitle = "第九章 魔女见习生伊蕾娜",
            blocks = blocks,
        )
        val pages = NativeStaticLayoutPager.paginateChapter(
            context = context,
            chapterIndex = 8,
            chapterTitle = "第九章 魔女见习生伊蕾娜",
            blocks = blocks,
            style = ReadingStyle(),
            contentWidthPx = 900,
            contentHeightPx = 1600,
            density = 3.0f,
        )
        assertTrue(pages.isNotEmpty())

        // Every TextSlice in paginateChapter must land at the exact same offset in extractChapterLogicalText!
        val textSlices = pages.flatMap { it.elements.filterIsInstance<PageElement.TextSlice>() }
        assertTrue(textSlices.isNotEmpty())
        for (slice in textSlices) {
            val clean = slice.text
                .toString()
                .replace("\u2060", "")
                .trimStart('\u3000')
            if (clean.isBlank()) continue
            val start = slice.startCharOffset
            val end = (start + clean.length).coerceAtMost(logicalText.length)
            assertEquals(
                "Offset mismatch for slice '$clean' at start=$start",
                clean,
                logicalText.substring(start, end),
            )
        }
    }

    @Test
    fun splitSentences_preservesOffsetsAndHandlesPunctuationAndLongClauses() {
        val text = "第一句话结束了。第二句带引号！「真的吗？」第三句在换行后\n继续展开，且长度适中。"
        val sentences = ChapterTextProvider.splitSentences(text)
        assertTrue(sentences.size >= 4)
        for (s in sentences) {
            assertTrue(s.startOffset >= 0 && s.endOffset <= text.length && s.endOffset > s.startOffset)
            assertEquals(
                text.substring(s.startOffset, s.endOffset).replace('\n', ' ').trim(),
                s.text,
            )
        }
    }

    @Test
    fun ttsSettings_jsonRoundTripPreservesAllFields() {
        val settings = TtsSettings(
            engineId = TtsEngineKind.CustomAiApi.id,
            defaultSpeechRate = 1.5f,
            selectedVoiceName = "cmn-cn-x-ccc-local",
            autoAdvanceChapter = false,
            followHighlight = true,
            pauseOnHeadsetDisconnect = true,
            customApiEndpoint = "https://api.example.com/v1/audio/speech",
            customApiKey = "sk-test-secret",
            customModelName = "tts-1-hd",
            customVoiceId = "nova",
        )
        val decoded = TtsSettings.fromJson(settings.toJson())
        assertEquals(settings, decoded)
        assertEquals(TtsEngineKind.CustomAiApi, decoded.engineKind)
    }
}
