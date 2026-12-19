package com.squartor.reader.ui.reader

import androidx.compose.ui.graphics.Color
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.readerPalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPaperWipeTransitionTest {

    @Test
    fun shouldTriggerReaderPaperWipe_detectsBackgroundOrTextChange() {
        val cream = readerPalettes[ReaderBackgroundId.paper]!!
        val pureWhite = readerPalettes[ReaderBackgroundId.green]!!
        val black = readerPalettes[ReaderBackgroundId.black]!!
        val creamSameVisual = cream.copy(label = "米白副本")
        val creamDifferentText = cream.copy(text = Color(0xFF000000))

        assertFalse(shouldTriggerReaderPaperWipe(cream, cream))
        assertFalse(shouldTriggerReaderPaperWipe(cream, creamSameVisual))
        assertTrue(shouldTriggerReaderPaperWipe(cream, pureWhite))
        assertTrue(shouldTriggerReaderPaperWipe(cream, black))
        assertTrue(shouldTriggerReaderPaperWipe(cream, creamDifferentText))
    }

    @Test
    fun computeReaderPaperWipeVisualFrame_sweepsLeftToRightCoveringExactRemainder() {
        val start = computeReaderPaperWipeVisualFrame(
            progress = 0f,
            widthPx = 1080f,
        )
        assertEquals(0f, start.seamX, 0.001f)
        assertEquals(0f, start.oldRegionLeftPx, 0.001f)
        assertEquals(1080f, start.oldRegionWidthPx, 0.001f)

        val mid = computeReaderPaperWipeVisualFrame(
            progress = 0.5f,
            widthPx = 1080f,
        )
        assertEquals(540f, mid.seamX, 0.001f)
        assertEquals(540f, mid.oldRegionLeftPx, 0.001f)
        assertEquals(540f, mid.oldRegionWidthPx, 0.001f)

        val end = computeReaderPaperWipeVisualFrame(
            progress = 1f,
            widthPx = 1080f,
        )
        assertEquals(1080f, end.seamX, 0.001f)
        assertEquals(1080f, end.oldRegionLeftPx, 0.001f)
        assertEquals(0f, end.oldRegionWidthPx, 0.001f)

        val clamped = computeReaderPaperWipeVisualFrame(
            progress = 1.5f,
            widthPx = 1080f,
        )
        assertEquals(1f, clamped.progress, 0.001f)
        assertEquals(0f, clamped.oldRegionWidthPx, 0.001f)
    }

    @Test
    fun computeReaderPaperWipeVisualFrame_fromRight_sweepsRightToLeftUncoveringRightEdgeFirst() {
        val start = computeReaderPaperWipeVisualFrame(
            progress = 0f,
            widthPx = 1080f,
            fromRight = true,
        )
        assertEquals(1080f, start.seamX, 0.001f)
        assertEquals(0f, start.oldRegionLeftPx, 0.001f)
        assertEquals(1080f, start.oldRegionWidthPx, 0.001f)

        val quarter = computeReaderPaperWipeVisualFrame(
            progress = 0.25f,
            widthPx = 1080f,
            fromRight = true,
        )
        assertEquals(810f, quarter.seamX, 0.001f)
        assertEquals(0f, quarter.oldRegionLeftPx, 0.001f)
        assertEquals(810f, quarter.oldRegionWidthPx, 0.001f)

        val mid = computeReaderPaperWipeVisualFrame(
            progress = 0.5f,
            widthPx = 1080f,
            fromRight = true,
        )
        assertEquals(540f, mid.seamX, 0.001f)
        assertEquals(0f, mid.oldRegionLeftPx, 0.001f)
        assertEquals(540f, mid.oldRegionWidthPx, 0.001f)

        val end = computeReaderPaperWipeVisualFrame(
            progress = 1f,
            widthPx = 1080f,
            fromRight = true,
        )
        assertEquals(0f, end.seamX, 0.001f)
        assertEquals(0f, end.oldRegionLeftPx, 0.001f)
        assertEquals(0f, end.oldRegionWidthPx, 0.001f)
    }

    @Test
    fun lerpReaderGlassColorsAndAppPalette_fastPathAtEndpointsAndInterpolateSmoothlyAtMidpoint() {
        val lightPalette = AppPalette(
            id = AppThemeId.wallpaper,
            label = "浅色",
            background = Color(0xFFF6F7FB),
            surface = Color(0xFFFFFFFF),
            card = Color(0xFFFFFFFF),
            cardAlt = Color(0xFFF0F1F6),
            line = Color(0xFFE0E2EA),
            primary = Color(0xFF4A6FA5),
            primarySoft = Color(0xFFA9C8F5),
            text = Color(0xFF1D1D1F),
            muted = Color(0xFF6E6E73),
            subtle = Color(0xFF8E8E93),
            blueMuted = Color(0xFF5D7FA8),
        )
        val darkPalette = AppPalette(
            id = AppThemeId.wallpaper,
            label = "深色",
            background = Color(0xFF000000),
            surface = Color(0xFF121214),
            card = Color(0xFF1C1C1E),
            cardAlt = Color(0xFF2C2C2E),
            line = Color(0xFF38383A),
            primary = Color(0xFF2F6FA8),
            primarySoft = Color(0xFFA9D5FF),
            text = Color(0xFFF5F5F7),
            muted = Color(0xFF98989D),
            subtle = Color(0xFF636366),
            blueMuted = Color(0xFF6488B2),
        )
        val lightPaper = ReaderPalette(ReaderBackgroundId.paper, "米白", Color(0xFFF5F0E6), Color(0xFF1D1D1F), Color.Gray)
        val darkPaper = ReaderPalette(ReaderBackgroundId.black, "纯黑", Color(0xFF000000), Color(0xFFE5E5EA), Color.Gray)
        val lightGlass = ReaderGlassColors.from(lightPalette, lightPaper, 0.5f)
        val darkGlass = ReaderGlassColors.from(darkPalette, darkPaper, 0.5f)

        assertSame(lightGlass, lerpReaderGlassColors(lightGlass, darkGlass, 0f))
        assertSame(darkGlass, lerpReaderGlassColors(lightGlass, darkGlass, 1f))
        assertSame(lightPalette, lerpReaderAppPalette(lightPalette, darkPalette, 0f))
        assertSame(darkPalette, lerpReaderAppPalette(lightPalette, darkPalette, 1f))

        val midGlass = lerpReaderGlassColors(lightGlass, darkGlass, 0.49f)
        assertFalse(midGlass.dark)
        assertTrue(midGlass.text.red > lightGlass.text.red && midGlass.text.red < darkGlass.text.red)
        assertTrue(midGlass.solidCard.red < lightGlass.solidCard.red && midGlass.solidCard.red > darkGlass.solidCard.red)
        assertEquals(1f, lightGlass.solidCard.alpha, 0.001f)
        assertEquals(1f, darkGlass.solidCard.alpha, 0.001f)
        assertEquals(1f, lightGlass.solidOrb.alpha, 0.001f)
        assertEquals(1f, darkGlass.solidOrb.alpha, 0.001f)
        assertEquals(1f, lightGlass.solidAccentCard(lightPalette.primary).alpha, 0.001f)
        assertEquals(1f, darkGlass.solidAccentCard(darkPalette.primary).alpha, 0.001f)

        val midDarkGlass = lerpReaderGlassColors(lightGlass, darkGlass, 0.51f)
        assertTrue(midDarkGlass.dark)

        val midPalette = lerpReaderAppPalette(lightPalette, darkPalette, 0.5f)
        assertTrue(midPalette.background.red < lightPalette.background.red)
        assertTrue(midPalette.background.red > darkPalette.background.red)
    }
}
