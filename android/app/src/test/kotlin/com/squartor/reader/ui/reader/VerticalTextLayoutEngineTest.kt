package com.squartor.reader.ui.reader

import android.graphics.Color
import android.text.TextPaint
import com.squartor.reader.model.ReadingStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VerticalTextLayoutEngineTest {

    @Test
    fun `vertical pagination lays columns right to left and supports punctuation, tate-chu-yoko and hit test`() {
        val bodyPaint = TextPaint().apply {
            textSize = 48f
            color = Color.BLACK
        }
        val titlePaint = TextPaint().apply {
            textSize = 62f
            color = Color.BLACK
        }
        val blocks = listOf(
            ReaderBlockItem(kind = "title", text = "第12話 応用編"),
            ReaderBlockItem(
                kind = "paragraph",
                text = "「え、先輩も？」彼女はそう言って笑った。カーテンのなか、25秒ほど沈黙が続いた。",
            ),
            ReaderBlockItem(
                kind = "paragraph",
                text = "English words like SQuartor rotate cleanly along vertical columns.",
            ),
        )
        val pages = VerticalTextLayoutEngine.paginateVerticalChapter(
            chapterIndex = 0,
            cleanChapterTitle = "第12話 応用編",
            expandedBlocks = blocks,
            style = ReadingStyle(verticalWriting = true, firstLineIndent = true),
            density = 2.5f,
            safeWidth = 900,
            safeHeight = 1400,
            textColorArgb = Color.BLACK,
            isPaperDark = false,
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
            boldBodyTypeface = null,
            imageAspectRatios = emptyMap(),
        )

        assertTrue("Expected at least 1 composed vertical page", pages.isNotEmpty())
        val firstSlice = pages.first().elements.filterIsInstance<PageElement.TextSlice>().firstOrNull()
        assertNotNull("Expected vertical TextSlice", firstSlice)
        val vData = firstSlice!!.verticalData
        assertNotNull("Expected non-null VerticalPageSliceData", vData)
        val cols = vData!!.columns
        assertTrue("Expected multiple vertical columns", cols.size >= 3)

        // Columns must strictly flow Right -> Left (descending X)
        for (i in 1 until cols.size) {
            assertTrue(
                "Column $i (x=${cols[i].x}) must sit to the left of column ${i - 1} (x=${cols[i - 1].x})",
                cols[i].x < cols[i - 1].x,
            )
        }

        val allRuns = cols.flatMap { it.runs }
        // 2-digit number `12` & `25` should render as Tate-chū-yoko
        assertTrue(
            "Expected tate-chu-yoko for 2-digit numbers",
            allRuns.any { it.text == "12" && it.kind == VerticalRunKind.TATE_CHU_YOKO } &&
                allRuns.any { it.text == "25" && it.kind == VerticalRunKind.TATE_CHU_YOKO },
        )
        // Longer Latin words should rotate +90°
        assertTrue(
            "Expected rotated +90° run for Latin words",
            allRuns.any { it.text.contains("SQuartor") && it.kind == VerticalRunKind.ROTATED_90 },
        )
        // Top-right punctuation (`。`, `、`) should be classified as PUNCT_TOP_RIGHT
        assertTrue(
            "Expected top-right punctuation runs",
            allRuns.any { it.text == "。" && it.kind == VerticalRunKind.PUNCT_TOP_RIGHT },
        )

        // Hit-test & range rect resolution
        val sampleRun = cols[1].runs.first()
        val hit = VerticalTextLayoutEngine.hitTestVerticalSlice(
            sliceIndex = 0,
            data = vData,
            touchX = sampleRun.x + sampleRun.width * 0.5f,
            touchY = sampleRun.y + sampleRun.height * 0.5f,
            horizontalMarginPx = 0f,
            topMarginPx = 0f,
        )
        assertNotNull("Expected valid hit test result", hit)
        assertEquals(sampleRun.startLogicalOffset, hit!!.logicalCharOffset)

        val rects = VerticalTextLayoutEngine.resolveVerticalRangeRects(
            data = vData,
            startOffset = sampleRun.startLogicalOffset,
            endOffset = sampleRun.endLogicalOffset + 3,
            horizontalMarginPx = 0f,
            topMarginPx = 0f,
        )
        assertTrue("Expected vertical highlight rects", rects.isNotEmpty())
    }
}
