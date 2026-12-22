package com.squartor.reader.data

import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.ui.reader.ReaderBlockItem

import java.util.WeakHashMap

/**
 * Pure-JVM manga vs. prose book classifier shared by Reader, Annotations Wall, and shelf/reader
 * runtime detection. Designed to prevent light-novel EPUBs with cover/frontispiece/color-insert
 * chapters from ever being misclassified or one-way locked into Manga Mode, while still recognizing
 * both newly imported and legacy tankobon/Kox.moe per-page manga EPUBs (even when legacy DB entries
 * carry archive-size-polluted `book.wordCount`/`book.pureTextCharCount`, per-page small headers,
 * or a single copyright/colophon page).
 */
object BookMangaDetector {

    enum class ChapterContentSignal {
        ImageOnly,
        Prose,
        Neutral,
    }

    private val PER_PAGE_TITLE_REGEX = Regex(
        "^(?:第[\\s\\u00A0\\u3000]*[0-9０-９]+[\\s\\u00A0\\u3000]*[页頁]|(?:page|img|pic|p)[._\\-\\s\\u00A0\\u3000]*[0-9０-９]+|[0-9０-９]{1,4})$",
        RegexOption.IGNORE_CASE,
    )

    private const val PROSE_BOOK_CHAR_THRESHOLD = 2_000
    private const val PROSE_CHAPTER_WORD_THRESHOLD = 500
    private const val PURE_IMAGE_BOOK_CHAR_MAX = 300
    private const val PER_PAGE_TITLE_MIN_CHAPTERS = 15
    private const val PER_PAGE_TITLE_MIN_RATIO = 0.60f
    private const val PER_PAGE_MANGA_MIN_PROSE_CHAPTERS = 2
    private const val PER_PAGE_MANGA_PROSE_AVG_CHARS = 60

    private const val PROSE_BLOCK_TOTAL_CHARS_THRESHOLD = 200
    private const val PROSE_SINGLE_PARAGRAPH_CHARS_THRESHOLD = 80
    private const val IMAGE_ONLY_MAX_TEXT_CHARS = 40

    private const val RUNTIME_MIN_MANGA_CHAPTERS = 8
    private const val RUNTIME_SKIP_FRONT_MATTER_CHAPTERS = 3
    private const val RUNTIME_MIN_LATE_IMAGE_ONLY_CHAPTERS = 3

    // O(1) weak cache keyed by the immutable `book.chapters` list instance so repeated
    // UI-thread scans (e.g. Annotations period switches) never re-run tens of thousands of
    // chapter-title regex matches while automatically invalidating on any chapter list update.
    private val classificationCacheLock = Any()
    private val perPageTitleCache = WeakHashMap<List<*>, Boolean>()
    private val mangaDecisionCache = WeakHashMap<List<*>, HashMap<Long, Boolean>>()
    private val proseDecisionCache = WeakHashMap<List<*>, HashMap<Long, Boolean>>()

    private fun bookMetaSignature(book: BookEntry): Long {
        val pureBits = (book.pureTextCharCount?.toLong() ?: Long.MIN_VALUE)
        return (book.format.ordinal.toLong() shl 48) xor pureBits
    }

    private fun hasPerPageMangaTitles(book: BookEntry): Boolean {
        val chapters = book.chapters
        if (chapters.size < PER_PAGE_TITLE_MIN_CHAPTERS) return false
        synchronized(classificationCacheLock) {
            perPageTitleCache[chapters]?.let { return it }
        }
        val pageTitleMatches = chapters.count { ch ->
            val trimmed = ch.title.trim { c -> c.isWhitespace() || c == '\uFEFF' || c == '\u00A0' }
            PER_PAGE_TITLE_REGEX.matches(trimmed)
        }
        val matched = pageTitleMatches >= (chapters.size * PER_PAGE_TITLE_MIN_RATIO).toInt()
        synchronized(classificationCacheLock) {
            perPageTitleCache[chapters] = matched
        }
        return matched
    }

    private fun computeIsDefinitelyProseBook(book: BookEntry, hasPerPageTitles: Boolean): Boolean {
        val chapters = book.chapters
        val hasVerifiedChapterWordCounts = chapters.any { (it.wordCount ?: 0) > 0 }
        val verifiedChapterSum = chapters.sumOf { (it.wordCount ?: 0).coerceAtLeast(0) }

        if (hasPerPageTitles) {
            if (!hasVerifiedChapterWordCounts) {
                // Legacy/polluted book-level wordCount or pureTextCharCount without per-chapter counts
                // must never override a strong 15+ per-page manga TOC. Runtime prose signals still guard.
                return false
            }
            val proseChapterCount = chapters.count { (it.wordCount ?: 0) > PROSE_CHAPTER_WORD_THRESHOLD }
            if (proseChapterCount >= PER_PAGE_MANGA_MIN_PROSE_CHAPTERS) return true
            if (verifiedChapterSum > PROSE_BOOK_CHAR_THRESHOLD &&
                verifiedChapterSum >= chapters.size * PER_PAGE_MANGA_PROSE_AVG_CHARS
            ) {
                return true
            }
            return false
        }

        val pureChars = book.pureTextCharCount
        if (pureChars != null && pureChars > PROSE_BOOK_CHAR_THRESHOLD) return true
        if (chapters.any { (it.wordCount ?: 0) > PROSE_CHAPTER_WORD_THRESHOLD }) return true
        if (hasVerifiedChapterWordCounts && verifiedChapterSum > PROSE_BOOK_CHAR_THRESHOLD) {
            return true
        }
        return false
    }

    /**
     * Returns true when verified text metadata positively identifies [book] as a prose/text book
     * (or non-EPUB text format such as TXT), acting as an unconditional veto against Manga Mode.
     *
     * Safeguards for real-world Kox.moe / legacy manga DB entries:
     * - Unverified legacy `book.wordCount` (when `pureTextCharCount == null` and every
     *   `chapter.wordCount == null`) is never trusted (old imports wrote `fileSizeBytes * 0.38`).
     * - When [book] exhibits strong per-page manga TOC numbering (`chapters.size >= 15` and `>= 60%`
     *   match [PER_PAGE_TITLE_REGEX], e.g. 220-page `第 001 頁..第 220 頁`):
     *   1. Legacy polluted `book.pureTextCharCount` without verified per-chapter `wordCount` cannot veto;
     *   2. Low per-page header text (`verifiedChapterSum < chapters.size * 60`) cannot veto;
     *   3. A single >500-word credit/colophon page (`proseChapterCount < 2`) cannot veto.
     */
    fun isDefinitelyProseBook(book: BookEntry): Boolean {
        if (book.format == BookFormat.cbz || book.format == BookFormat.webComic) return false
        if (book.format != BookFormat.epub) return true
        val chapters = book.chapters
        val sig = bookMetaSignature(book)
        synchronized(classificationCacheLock) {
            proseDecisionCache[chapters]?.get(sig)?.let { return it }
        }
        val res = computeIsDefinitelyProseBook(book, hasPerPageMangaTitles(book))
        synchronized(classificationCacheLock) {
            proseDecisionCache.getOrPut(chapters) { HashMap(2) }[sig] = res
        }
        return res
    }

    /**
     * Static Frame-0 metadata detector for manga/comic EPUBs.
     *
     * Rules:
     * 1. Non-EPUB formats (TXT, etc.) and books vetoed by [isDefinitelyProseBook] always return false.
     * 2. Positive manga signals:
     *    - `chapters.size >= 15` and at least 60% of chapter titles match per-page numbering
     *      (`第 001 頁` / `Page 001` / `img_001` / `pic-1` / `p.1` / `001`), OR
     *    - `pureTextCharCount != null && pureTextCharCount <= 300 && chapters.size >= 8`.
     */
    fun isMangaBook(book: BookEntry): Boolean {
        if (book.format == BookFormat.cbz || book.format == BookFormat.webComic) return true
        if (book.format != BookFormat.epub) return false
        val chapters = book.chapters
        val sig = bookMetaSignature(book)
        synchronized(classificationCacheLock) {
            mangaDecisionCache[chapters]?.get(sig)?.let { return it }
        }
        val perPage = hasPerPageMangaTitles(book)
        val isProse = computeIsDefinitelyProseBook(book, perPage)
        val res = if (isProse) {
            false
        } else if (perPage) {
            true
        } else {
            val pureChars = book.pureTextCharCount
            pureChars != null && pureChars <= PURE_IMAGE_BOOK_CHAR_MAX && chapters.size >= RUNTIME_MIN_MANGA_CHAPTERS
        }
        synchronized(classificationCacheLock) {
            proseDecisionCache.getOrPut(chapters) { HashMap(2) }[sig] = isProse
            mangaDecisionCache.getOrPut(chapters) { HashMap(2) }[sig] = res
        }
        return res
    }

    /**
     * Classifies a single loaded chapter's parsed [blocks] into [ChapterContentSignal]:
     * - [ChapterContentSignal.Prose]: total non-image text >= 200 chars OR any single paragraph > 80 chars.
     * - [ChapterContentSignal.ImageOnly]: contains at least one image block and total non-image text <= 40 chars.
     * - [ChapterContentSignal.Neutral]: empty, title-only divider, or short mixed caption page.
     */
    fun classifyChapterBlocks(blocks: List<ReaderBlockItem>): ChapterContentSignal {
        if (blocks.isEmpty()) return ChapterContentSignal.Neutral
        var hasImage = false
        var totalTextChars = 0
        var maxParagraphChars = 0
        for (block in blocks) {
            val isImageBlock = block.kind.equals("image", ignoreCase = true) || !block.imageSrc.isNullOrBlank()
            if (isImageBlock) {
                hasImage = true
                continue
            }
            val trimmedLen = block.text.trim().length
            if (trimmedLen > 0) {
                totalTextChars += trimmedLen
                if (trimmedLen > maxParagraphChars) {
                    maxParagraphChars = trimmedLen
                }
            }
        }
        if (totalTextChars >= PROSE_BLOCK_TOTAL_CHARS_THRESHOLD ||
            maxParagraphChars > PROSE_SINGLE_PARAGRAPH_CHARS_THRESHOLD
        ) {
            return ChapterContentSignal.Prose
        }
        if (hasImage && totalTextChars <= IMAGE_ONLY_MAX_TEXT_CHARS) {
            return ChapterContentSignal.ImageOnly
        }
        return ChapterContentSignal.Neutral
    }

    /**
     * Dynamic, bidirectional runtime resolver for Reader Manga Mode:
     * - Unconditionally returns `false` for non-EPUB or [isDefinitelyProseBook].
     * - For statically matched manga ([isMangaBook] == true): tolerates a single colophon/afterword
     *   text page, revoking Manga Mode only when observed [ChapterContentSignal.Prose] chapters reach
     *   at least 2 AND outnumber observed [ChapterContentSignal.ImageOnly] chapters.
     * - For non-static runtime fallback: observing ANY single [ChapterContentSignal.Prose] chapter
     *   immediately clears Manga Mode back to `false` (preventing one-way lock-in on legacy novels);
     *   otherwise requires `chapters.size >= 8` and at least 3 distinct [ChapterContentSignal.ImageOnly]
     *   chapters at `chIdx >= 3` (never triggered solely by Chapter 0..2 covers/color inserts).
     */
    fun resolveRuntimeMangaMode(
        book: BookEntry,
        observedSignals: Map<Int, ChapterContentSignal>,
    ): Boolean {
        if (book.format == BookFormat.cbz || book.format == BookFormat.webComic) return true
        if (book.format != BookFormat.epub) return false
        if (isDefinitelyProseBook(book)) return false

        val proseCount = observedSignals.values.count { it == ChapterContentSignal.Prose }
        val imageOnlyCount = observedSignals.values.count { it == ChapterContentSignal.ImageOnly }

        if (isMangaBook(book)) {
            return !(proseCount >= 2 && proseCount > imageOnlyCount)
        }

        // Bidirectional self-correction for non-static runtime fallback: any prose chapter vetoes immediately.
        if (proseCount > 0) return false

        if (book.chapters.size < RUNTIME_MIN_MANGA_CHAPTERS) return false
        val lateImageOnlyCount = observedSignals.count { (chapterIndex, signal) ->
            chapterIndex >= RUNTIME_SKIP_FRONT_MATTER_CHAPTERS && signal == ChapterContentSignal.ImageOnly
        }
        return lateImageOnlyCount >= RUNTIME_MIN_LATE_IMAGE_ONLY_CHAPTERS
    }
}
