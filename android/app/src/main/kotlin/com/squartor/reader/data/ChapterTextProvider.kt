package com.squartor.reader.data

import androidx.compose.runtime.Immutable
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.ReaderBlockItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class AudiobookSentence(
    val index: Int,
    val text: String,
    val startOffset: Int,
    val endOffset: Int,
)

/**
 * Decoupled chapter logical-text loader for background Audiobook / TTS playback.
 * Uses [NativeStaticLayoutPager.extractChapterLogicalText] so character offsets stay locked 1:1
 * with [NativeStaticLayoutPager.paginateChapter] even when the screen is off and no Compose layout exists.
 */
object ChapterTextProvider {

    suspend fun loadChapterLogicalText(
        book: BookEntry,
        chapterIndex: Int,
    ): String = withContext(Dispatchers.IO) {
        val ch = book.chapters.getOrNull(chapterIndex) ?: return@withContext ""
        val blocks: List<ReaderBlockItem> = when (book.format) {
            BookFormat.epub -> {
                val raw = EpubStreamEngine.readChapterBlocks(ch, book.sourcePath)
                raw.map {
                    ReaderBlockItem(
                        kind = it.kind,
                        text = it.text,
                        imageSrc = it.imageSrc,
                        inlineSpans = it.inlineSpans,
                        align = it.align,
                        noIndent = it.noIndent,
                        imageSizeHint = it.imageSizeHint,
                    )
                }
            }
            BookFormat.mobi -> {
                val raw = MobiStreamEngine.readChapterBlocks(
                    chapter = ch,
                    fallbackMobiPath = book.sourcePath,
                    fallbackBookDir = book.bookDir,
                    fallbackSourceUri = book.sourceUri,
                )
                raw.map {
                    ReaderBlockItem(
                        kind = it.kind,
                        text = it.text,
                        imageSrc = it.imageSrc,
                        inlineSpans = it.inlineSpans,
                        align = it.align,
                        noIndent = it.noIndent,
                        imageSizeHint = it.imageSizeHint,
                    )
                }
            }
            BookFormat.pdf, BookFormat.cbz, BookFormat.webComic -> emptyList()
            BookFormat.webNovel -> {
                val raw = com.squartor.reader.novel.WebNovelStreamEngine.readChapterBlocks(book, ch)
                raw.map {
                    ReaderBlockItem(
                        kind = it.kind,
                        text = it.text,
                        imageSrc = it.imageSrc,
                        inlineSpans = it.inlineSpans,
                        align = it.align,
                        noIndent = it.noIndent,
                        imageSizeHint = it.imageSizeHint,
                    )
                }
            }
            BookFormat.txt -> {
                val txtContent = TxtStreamEngine.readChapterText(
                    chapter = ch,
                    fallbackTxtPath = book.sourcePath,
                    fallbackBookDir = book.bookDir,
                    fallbackSourceUri = book.sourceUri,
                )
                txtContent.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { ReaderBlockItem(kind = "paragraph", text = it) }
            }
        }
        if (blocks.isEmpty()) return@withContext ""
        NativeStaticLayoutPager.extractChapterLogicalText(
            chapterIndex = chapterIndex,
            chapterTitle = ch.title,
            blocks = blocks,
        )
    }

    /**
     * Splits chapter logical text into natural audiobook utterances while preserving exact
     * character offsets back to the paginated text layout.
     */
    fun splitSentences(text: String): List<AudiobookSentence> {
        if (text.isBlank()) return emptyList()
        val out = ArrayList<AudiobookSentence>(64)
        var cursor = 0
        val n = text.length
        while (cursor < n) {
            while (cursor < n && text[cursor].isWhitespace()) cursor++
            if (cursor >= n) break
            val start = cursor
            var end = cursor
            var charCount = 0
            while (end < n) {
                val ch = text[end]
                end++
                charCount++
                if (ch == '\n') break
                if (ch == '。' || ch == '！' || ch == '？' || ch == '!' || ch == '?' || ch == '；' || ch == ';') {
                    while (end < n && isClosingQuote(text[end])) end++
                    break
                }
                if (ch == '.' && (end >= n || text[end].isWhitespace() || isClosingQuote(text[end]))) {
                    while (end < n && isClosingQuote(text[end])) end++
                    break
                }
                if (charCount >= 110 && (ch == '，' || ch == ',' || ch == '、' || ch == '：' || ch == ':')) {
                    break
                }
                if (charCount >= 165) {
                    break
                }
            }
            var trimEnd = end
            while (trimEnd > start && text[trimEnd - 1].isWhitespace()) trimEnd--
            if (trimEnd > start) {
                val seg = text.substring(start, trimEnd).replace('\n', ' ').trim()
                if (seg.any { it.isLetterOrDigit() || isCjkChar(it) }) {
                    out.add(
                        AudiobookSentence(
                            index = out.size,
                            text = seg,
                            startOffset = start,
                            endOffset = trimEnd,
                        ),
                    )
                }
            }
            cursor = end
        }
        return out
    }

    fun estimateSentenceDurationSec(text: String, speechRate: Float): Float {
        val effectiveRate = speechRate.coerceIn(0.5f, 3.0f)
        val cjkCount = text.count { isCjkChar(it) }
        val nonCjkWords = text.split(Regex("\\s+")).count { it.any { c -> c.isLetterOrDigit() && !isCjkChar(c) } }
        // ~4.4 CJK chars/sec or ~2.6 English words/sec at 1.0x
        val baseSec = (cjkCount / 4.4f) + (nonCjkWords / 2.6f) + 0.35f
        return (baseSec / effectiveRate).coerceAtLeast(0.6f)
    }

    private fun isClosingQuote(c: Char): Boolean =
        c == '”' || c == '’' || c == '」' || c == '』' || c == '》' || c == '"' || c == '\'' || c == ')' || c == '）'

    private fun isCjkChar(c: Char): Boolean {
        val code = c.code
        return (code in 0x4E00..0x9FFF) ||
            (code in 0x3400..0x4DBF) ||
            (code in 0x3040..0x30FF) ||
            (code in 0xAC00..0xD7AF)
    }
}
