package com.squartor.reader.ui

import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter

internal fun sampleBooks(): List<BookEntry> = listOf(
    BookEntry(
        id = "b1",
        title = "魔女之旅 01",
        author = "白石定规",
        format = BookFormat.epub,
        bookDir = "/tmp/b1",
        sourcePath = "/tmp/b1.epub",
        importedAtMillis = 1_700_000_000_000L,
        chapters = listOf(ReaderChapter(title = "第一章", href = "ch1.xhtml", filePath = "ch1.xhtml")),
        progress = 0.25,
        lastReadAtMillis = 1_700_000_100_000L,
    ),
    BookEntry(
        id = "b2",
        title = "魔女之旅 02",
        author = "白石定规",
        format = BookFormat.txt,
        bookDir = "/tmp/b2",
        sourcePath = "/tmp/b2.txt",
        importedAtMillis = 1_699_999_000_000L,
        chapters = listOf(ReaderChapter(title = "序章", href = "ch0.txt", filePath = "ch0.txt")),
        progress = 0.09,
        lastReadAtMillis = 1_700_000_050_000L,
    ),
)
