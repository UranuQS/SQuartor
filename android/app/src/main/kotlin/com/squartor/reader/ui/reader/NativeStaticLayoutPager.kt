package com.squartor.reader.ui.reader

import android.graphics.Typeface
import android.text.StaticLayout
import androidx.compose.ui.geometry.Rect as ComposeRect
import com.squartor.reader.data.ImageSizeHint
import com.squartor.reader.data.InlineStyleSpan

data class ReaderBlockItem(
    val kind: String,
    val text: String,
    val imageSrc: String? = null,
    val inlineSpans: List<InlineStyleSpan> = emptyList(),
    val align: String? = null,
    val noIndent: Boolean = false,
    val imageSizeHint: ImageSizeHint? = null,
)

data class PageFootnoteHit(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val label: String,
    val content: String,
)

sealed interface PageElement {
    val yOffset: Float
    val height: Float

    data class TextSlice(
        val text: CharSequence,
        val isTitle: Boolean,
        override val yOffset: Float,
        override val height: Float,
        val masterLayout: StaticLayout? = null,
        val startLine: Int = 0,
        val endLine: Int = 0,
        val lineTopPx: Int = 0,
        val lineBottomPx: Int = 0,
        val isQuote: Boolean = false,
        val align: String? = null,
        val quoteInsetPx: Float = 0f,
        val cachedWidthPx: Int = 0,
        val cachedColorArgb: Int = 0,
        val startCharOffset: Int = 0,
        val endCharOffset: Int = 0,
        val justifiedData: JustifiedSliceData? = null,
        val footnotes: List<PageFootnoteHit> = emptyList(),
        val hasLeadingIndent: Boolean = false,
        val paraBaseOffset: Int = 0,
        val verticalData: VerticalPageSliceData? = null,
    ) : PageElement

    data class ImageSlice(
        val imageSrc: String,
        override val yOffset: Float,
        override val height: Float,
        val startCharOffset: Int = 0,
        val endCharOffset: Int = 0,
        val maxWidthPx: Float = 0f,
        val align: String? = null,
        val isSmallOrnament: Boolean = false,
    ) : PageElement
}

data class ComposedPage(
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndex: Int,
    val totalPagesInChapter: Int,
    val elements: List<PageElement>,
    val plainSnippet: String,
    val startCharOffset: Int = 0,
    val endCharOffset: Int = 0,
)

typealias PaginatedPage = ComposedPage

data class CharHitResult(
    val sliceIndex: Int,
    val logicalCharOffset: Int,
    val lineRect: ComposeRect,
)

internal data class CjkKernAdjustment(
    val index: Int,
    val advanceEm: Float,
    val drawShiftEm: Float,
)

data class JustifiedDrawRun(
    val text: String,
    val x: Float,
    val styleBits: Int,
    val alphaFactor: Float,
    val isFootnote: Boolean = false,
    val colorArgb: Int? = null,
    val startLogicalOffset: Int = -1,
    val endLogicalOffset: Int = -1,
    val advanceWidth: Float = 0f,
)

data class JustifiedLineDecoration(
    val startX: Float,
    val endX: Float,
    val isUnderline: Boolean,
    val isStrikethrough: Boolean,
    val alphaFactor: Float,
)

data class JustifiedLineData(
    val lineIndex: Int,
    val baselineOffsetPx: Float,
    val runs: List<JustifiedDrawRun>,
    val decorations: List<JustifiedLineDecoration>? = null,
    val footnotes: List<PageFootnoteHit>? = null,
)

data class JustifiedSliceData(
    val lines: List<JustifiedLineData?>,
    val boldTypeface: Typeface?,
)
