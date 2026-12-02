package com.squartor.reader.data

import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderBlockItem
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EpubImageSizingTest {

    @Test
    fun parseHtmlToBlocks_extractsCssAndHtmlAndWrapperImageSizeHints() {
        val html = """
            <html>
              <head>
                <style>
                  img { width: 100%; }
                  img.dot { width: auto; height: 1.5em; }
                  .badge-wrap { width: 14%; }
                  .badge-wrap img { width: 100%; }
                </style>
              </head>
              <body>
                <p style="text-align: center"><img class="dot" src="../Images/dot.png" /></p>
                <div class="badge-wrap"><img src="../Images/badge.png" /></div>
                <p><img src="../Images/icon.png" width="32" height="32" /></p>
              </body>
            </html>
        """.trimIndent()

        val blocks = EpubStreamEngine.parseHtmlToBlocks(
            html = html,
            epubPath = "/tmp/fake.epub",
            entryHref = "Text/title.xhtml",
            startAnchor = null,
            endAnchor = null,
        )

        val imgBlocks = blocks.filter { it.kind == "image" }
        assertEquals(3, imgBlocks.size)

        // 1) img.dot overrides blanket `width: 100%` with `width: auto; height: 1.5em`
        val dotHint = imgBlocks[0].imageSizeHint
        assertNotNull(dotHint)
        assertNull("width: auto must clear blanket img { width: 100% }", dotHint!!.width)
        assertEquals(CssLength(1.5f, CssLengthUnit.EM), dotHint.height)

        // 2) Wrapper `.badge-wrap { width: 14% }` combines with child `width: 100%` -> 14%
        val wrapHint = imgBlocks[1].imageSizeHint
        assertNotNull(wrapHint)
        assertEquals(CssLengthUnit.PERCENT, wrapHint!!.width?.unit)
        assertEquals(14f, wrapHint.width?.value ?: 0f, 0.01f)

        // 3) Blanket `img { width: 100% }` applies to 3rd img while HTML `height="32"` fills unset height
        val attrHint = imgBlocks[2].imageSizeHint
        assertNotNull(attrHint)
        assertEquals(CssLength(32f, CssLengthUnit.PX), attrHint!!.height)
    }

    @Test
    fun computeImageLayoutBox_neverUpscaleTinyOrnamentOrBlanketFullWidthTinyIcon() {
        val safeW = 960
        val safeH = 1950
        val density = 2.8125f
        val bodyTextSizePx = 56f

        // Tiny 48x48 orange circle with no CSS stays 48dp x 48dp (~135px), never 960x960
        val noCssDot = NativeStaticLayoutPager.computeImageLayoutBox(
            aspectRatio = 1f,
            intrinsicSizePx = 48 to 48,
            sizeHint = null,
            safeWidthPx = safeW,
            safeHeightPx = safeH,
            density = density,
            bodyTextSizePx = bodyTextSizePx,
        )
        assertTrue(noCssDot.isSmallOrnament)
        assertEquals(48f * density, noCssDot.widthPx, 0.5f)
        assertEquals(48f * density, noCssDot.heightPx, 0.5f)

        // Tiny 64x64 circle even with rogue blanket `img { width: 100% }` refuses 15x upscale
        val blanketDot = NativeStaticLayoutPager.computeImageLayoutBox(
            aspectRatio = 1f,
            intrinsicSizePx = 64 to 64,
            sizeHint = ImageSizeHint(width = CssLength(100f, CssLengthUnit.PERCENT)),
            safeWidthPx = safeW,
            safeHeightPx = safeH,
            density = density,
            bodyTextSizePx = bodyTextSizePx,
        )
        assertTrue(blanketDot.isSmallOrnament)
        assertEquals(64f * density, blanketDot.widthPx, 0.5f)
        assertEquals(64f * density, blanketDot.heightPx, 0.5f)

        // High-res 512x512 circle constrained via CSS `width: 1.5em` renders at 1.5em x 1.5em
        val cssEmCircle = NativeStaticLayoutPager.computeImageLayoutBox(
            aspectRatio = 1f,
            intrinsicSizePx = 512 to 512,
            sizeHint = ImageSizeHint(width = CssLength(1.5f, CssLengthUnit.EM)),
            safeWidthPx = safeW,
            safeHeightPx = safeH,
            density = density,
            bodyTextSizePx = bodyTextSizePx,
        )
        assertTrue(cssEmCircle.isSmallOrnament)
        assertEquals(1.5f * bodyTextSizePx, cssEmCircle.widthPx, 0.5f)
        assertEquals(1.5f * bodyTextSizePx, cssEmCircle.heightPx, 0.5f)

        // Thin horizontal divider 600x16 keeps ~25.6px height instead of being inflated to 18% viewport (~351px)
        val thinRule = NativeStaticLayoutPager.computeImageLayoutBox(
            aspectRatio = 4f,
            intrinsicSizePx = 600 to 16,
            sizeHint = null,
            safeWidthPx = safeW,
            safeHeightPx = safeH,
            density = density,
            bodyTextSizePx = bodyTextSizePx,
        )
        assertTrue(thinRule.isSmallOrnament)
        assertEquals(safeW.toFloat(), thinRule.widthPx, 0.5f)
        assertTrue("Thin rule must stay compact (<60px), got ${thinRule.heightPx}", thinRule.heightPx < 60f)

        // Normal full-size light novel illustration (1000x1400) fills viewport width normally
        val fullIllust = NativeStaticLayoutPager.computeImageLayoutBox(
            aspectRatio = 1000f / 1400f,
            intrinsicSizePx = 1000 to 1400,
            sizeHint = null,
            safeWidthPx = safeW,
            safeHeightPx = safeH,
            density = density,
            bodyTextSizePx = bodyTextSizePx,
        )
        assertFalse(fullIllust.isSmallOrnament)
        assertEquals(safeW.toFloat(), fullIllust.widthPx, 0.5f)
        assertEquals(safeW.toFloat() / (1000f / 1400f), fullIllust.heightPx, 1f)

        // Compact cover (300x450) in an image-only chapter fills width cleanly
        val coverChapter = NativeStaticLayoutPager.computeImageLayoutBox(
            aspectRatio = 300f / 450f,
            intrinsicSizePx = 300 to 450,
            sizeHint = null,
            safeWidthPx = safeW,
            safeHeightPx = safeH,
            density = density,
            bodyTextSizePx = bodyTextSizePx,
            isImageOnlyChapter = true,
        )
        assertFalse(coverChapter.isSmallOrnament)
        assertEquals(safeW.toFloat(), coverChapter.widthPx, 0.5f)
    }

    @Test
    fun paginateChapter_titlePageWithSmallOrangeDotFitsSinglePageWithoutOverflow() {
        val context = RuntimeEnvironment.getApplication()
        val dotSrc = "test://makeine/orange_dot_48.png"
        NativeStaticLayoutPager.recordImageDimensions(dotSrc, 48, 48)

        val blocks = listOf(
            ReaderBlockItem(kind = "heading", text = "败北女角太多了！", align = "center"),
            ReaderBlockItem(kind = "paragraph", text = "Too Many LOSING Heroines!", align = "center"),
            ReaderBlockItem(kind = "image", text = "", imageSrc = dotSrc, align = "center"),
            ReaderBlockItem(kind = "paragraph", text = "著：雨森焚火 / 插画：いみぎむる", align = "center"),
        )

        val pages = NativeStaticLayoutPager.paginateChapter(
            context = context,
            chapterIndex = 0,
            chapterTitle = "封面",
            blocks = blocks,
            style = ReadingStyle(),
            contentWidthPx = 960,
            contentHeightPx = 1950,
            density = 2.8125f,
        )

        assertEquals("Title page with small 48x48 dot should fit on 1 page", 1, pages.size)
        val imgSlice = pages[0].elements.filterIsInstance<PageElement.ImageSlice>().single()
        assertTrue(imgSlice.isSmallOrnament)
        assertTrue("Dot maxWidthPx should be < 200px, got ${imgSlice.maxWidthPx}", imgSlice.maxWidthPx in 100f..160f)
        assertTrue("Dot height should be < 200px, got ${imgSlice.height}", imgSlice.height in 100f..160f)
    }
}
