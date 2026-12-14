package com.squartor.reader

import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.ui.graphics.Color
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.computeOptimizedVitroBlurDp
import com.squartor.reader.ui.reader.ComposedPage
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.resolveSingleCoverTargetOnPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroCurveMathTest {

    @Test
    fun openSprings_crispUnifiedAppleBooksLaunchAndNoExcessiveOvershoot() {
        val xSpec = FloatSpringSpec(
            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
            stiffness = HeroMotionSpec.OPEN_X_STIFFNESS,
            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
        )
        val ySpec = FloatSpringSpec(
            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
            stiffness = HeroMotionSpec.OPEN_Y_STIFFNESS,
            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
        )

        assertEquals(HeroMotionSpec.OPEN_X_STIFFNESS, HeroMotionSpec.OPEN_Y_STIFFNESS, 0.01f)

        val durXMs = xSpec.getDurationNanos(0f, 1f, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY) / 1_000_000f
        val durYMs = ySpec.getDurationNanos(0f, 1f, HeroMotionSpec.OPEN_Y_INITIAL_VELOCITY) / 1_000_000f
        assertTrue("Expected X settle 260..520ms, got $durXMs", durXMs in 260f..520f)
        assertTrue("Expected Y settle 260..520ms, got $durYMs", durYMs in 260f..520f)

        val x120 = xSpec.getValueFromNanos(120L * 1_000_000L, 0f, 1f, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY)
        val x240 = xSpec.getValueFromNanos(240L * 1_000_000L, 0f, 1f, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY)
        assertTrue("X at 120ms should ease gracefully in 0.40..0.75, got $x120", x120 in 0.40f..0.75f)
        assertTrue("X at 240ms should reach >= 0.80, got $x240", x240 >= 0.80f)

        for (ms in 0..600 step 10) {
            val ns = ms * 1_000_000L
            val xv = xSpec.getValueFromNanos(ns, 0f, 1f, HeroMotionSpec.OPEN_X_INITIAL_VELOCITY)
            val yv = ySpec.getValueFromNanos(ns, 0f, 1f, HeroMotionSpec.OPEN_Y_INITIAL_VELOCITY)
            assertTrue("X overshoot at ${ms}ms: $xv", xv <= 1.01f && xv >= 0f)
            assertTrue("Y overshoot at ${ms}ms: $yv", yv <= 1.01f && yv >= 0f)
        }
    }

    @Test
    fun closeSprings_briskAppleBooksDepartureAndZeroUndershoot() {
        val xSpec = FloatSpringSpec(
            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
            stiffness = HeroMotionSpec.CLOSE_X_STIFFNESS,
            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
        )
        val ySpec = FloatSpringSpec(
            dampingRatio = HeroMotionSpec.DAMPING_CRITICAL,
            stiffness = HeroMotionSpec.CLOSE_Y_STIFFNESS,
            visibilityThreshold = HeroMotionSpec.AXIS_VISIBILITY_THRESHOLD,
        )

        assertEquals(HeroMotionSpec.CLOSE_X_STIFFNESS, HeroMotionSpec.CLOSE_Y_STIFFNESS, 0.01f)

        val durXMs = xSpec.getDurationNanos(1f, 0f, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY) / 1_000_000f
        val durYMs = ySpec.getDurationNanos(1f, 0f, HeroMotionSpec.CLOSE_Y_INITIAL_VELOCITY) / 1_000_000f
        assertTrue("Expected close X settle 210..480ms, got $durXMs", durXMs in 210f..480f)
        assertTrue("Expected close Y settle 210..480ms, got $durYMs", durYMs in 210f..480f)

        val x140 = xSpec.getValueFromNanos(140L * 1_000_000L, 1f, 0f, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
        assertTrue("Close X at 140ms should depart cleanly <= 0.45, got $x140", x140 <= 0.45f)

        for (ms in 0..600 step 10) {
            val ns = ms * 1_000_000L
            val xv = xSpec.getValueFromNanos(ns, 1f, 0f, HeroMotionSpec.CLOSE_X_INITIAL_VELOCITY)
            val yv = ySpec.getValueFromNanos(ns, 1f, 0f, HeroMotionSpec.CLOSE_Y_INITIAL_VELOCITY)
            assertTrue("X undershoot at ${ms}ms: $xv", xv >= -0.01f && xv <= 1.01f)
            assertTrue("Y undershoot at ${ms}ms: $yv", yv >= -0.01f && yv <= 1.01f)
        }
    }

    @Test
    fun slotShadowConfig_matchesExactElevationsForEachSlotKind() {
        val sampleAmbient = Color(0xFF4F7CAC)

        val heroLight = resolveHeroSlotShadowConfig(HeroLandingSlotKind.ReadingNowHero, isLight = true, sampleAmbient)
        val heroDark = resolveHeroSlotShadowConfig(HeroLandingSlotKind.ReadingNowHero, isLight = false, sampleAmbient)
        assertEquals(11f, heroLight.elevationDp, 0.01f)
        assertEquals(15f, heroDark.elevationDp, 0.01f)
        assertEquals(0.28f, heroLight.tint.alpha, 0.01f)
        assertEquals(0.62f, heroDark.tint.alpha, 0.01f)
        assertEquals(0f, heroLight.tint.red, 0.001f)
        assertEquals(0f, heroDark.tint.red, 0.001f)

        val shelfListLight = resolveHeroSlotShadowConfig(HeroLandingSlotKind.ShelfList, isLight = true, sampleAmbient)
        val shelfListDark = resolveHeroSlotShadowConfig(HeroLandingSlotKind.ShelfList, isLight = false, sampleAmbient)
        assertEquals(7f, shelfListLight.elevationDp, 0.01f)
        assertEquals(10f, shelfListDark.elevationDp, 0.01f)

        val shelfGridLight = resolveHeroSlotShadowConfig(HeroLandingSlotKind.ShelfGrid3, isLight = true, sampleAmbient)
        val shelfGridDark = resolveHeroSlotShadowConfig(HeroLandingSlotKind.ShelfGrid3, isLight = false, sampleAmbient)
        assertEquals(6f, shelfGridLight.elevationDp, 0.01f)
        assertEquals(9f, shelfGridDark.elevationDp, 0.01f)
        assertEquals(0.20f, shelfGridLight.tint.alpha, 0.01f)
        assertEquals(0.50f, shelfGridDark.tint.alpha, 0.01f)

        assertEquals(0f, resolveHeroSlotShadowConfig(HeroLandingSlotKind.ReadingNowRecent, true, sampleAmbient).elevationDp, 0.01f)
        assertEquals(0f, resolveHeroSlotShadowConfig(HeroLandingSlotKind.SeriesGrid, false, sampleAmbient).elevationDp, 0.01f)
        assertEquals(0f, resolveHeroSlotShadowConfig(HeroLandingSlotKind.SeriesList, true, sampleAmbient).elevationDp, 0.01f)
        assertEquals(0f, resolveHeroSlotShadowConfig(HeroLandingSlotKind.Other, false, sampleAmbient).elevationDp, 0.01f)
    }

    @Test
    fun heroCardSize_preservesEndpointsMonotonicGrowthAndShelfAspect() {
        val startW = 296f
        val startH = 436f
        val screenW = 1080f
        val screenH = 2400f
        val startAspect = startW / startH
        val screenAspect = screenW / screenH

        val s0 = computeHeroCardSize(startW, startH, screenW, screenH, tx = 0f, ty = 0f)
        assertEquals(startW, s0.width, 0.01f)
        assertEquals(startH, s0.height, 0.01f)

        val s1 = computeHeroCardSize(startW, startH, screenW, screenH, tx = 1f, ty = 1f)
        assertEquals(screenW, s1.width, 0.01f)
        assertEquals(screenH, s1.height, 0.01f)

        assertTrue(
            "Expected FULLY_EXPANDED_THRESHOLD >= 0.998f, got ${HeroMotionSpec.FULLY_EXPANDED_THRESHOLD}",
            HeroMotionSpec.FULLY_EXPANDED_THRESHOLD >= 0.998f,
        )
        val sSnap = computeHeroCardSize(
            startW,
            startH,
            screenW,
            screenH,
            tx = HeroMotionSpec.FULLY_EXPANDED_THRESHOLD,
            ty = HeroMotionSpec.FULLY_EXPANDED_THRESHOLD,
        )
        assertTrue("Expected snap-free width <2.5px at threshold, got ${sSnap.width}", screenW - sSnap.width < 2.5f)
        assertTrue("Expected snap-free height <5px at threshold, got ${sSnap.height}", screenH - sSnap.height < 5f)

        var prevW = s0.width
        var prevH = s0.height
        var prevAspect = startAspect
        for (i in 1..20) {
            val t = i / 20f
            val cur = computeHeroCardSize(startW, startH, screenW, screenH, tx = t, ty = t)
            val curAspect = cur.width / cur.height
            assertTrue("Width must grow monotonically at t=$t", cur.width >= prevW - 0.001f)
            assertTrue("Height must grow monotonically at t=$t", cur.height >= prevH - 0.001f)
            assertTrue("Aspect must stay in screenAspect..startAspect at t=$t: $curAspect", curAspect >= screenAspect - 0.001f && curAspect <= startAspect + 0.001f)
            assertTrue("Aspect must decrease monotonically at t=$t: $curAspect > $prevAspect", curAspect <= prevAspect + 0.001f)
            prevW = cur.width
            prevH = cur.height
            prevAspect = curAspect
        }
    }

    @Test
    fun fittedCoverRectInBox_preservesImageAspectAndCentersCleanly() {
        val wideBox = computeFittedCoverRectInBox(
            boxLeft = 60f,
            boxTop = 300f,
            boxWidth = 960f,
            boxHeight = 1600f,
            imageAspect = 0.70f,
        )
        assertEquals(960f, wideBox.width, 0.5f)
        assertEquals(960f / 0.70f, wideBox.height, 0.5f)
        assertEquals(60f, wideBox.left, 0.5f)
        assertEquals(300f + (1600f - wideBox.height) * 0.5f, wideBox.top, 0.5f)

        val tallBox = computeFittedCoverRectInBox(
            boxLeft = 60f,
            boxTop = 300f,
            boxWidth = 960f,
            boxHeight = 1000f,
            imageAspect = 0.70f,
        )
        assertEquals(1000f, tallBox.height, 0.5f)
        assertEquals(700f, tallBox.width, 0.5f)
        assertEquals(60f + (960f - 700f) * 0.5f, tallBox.left, 0.5f)
        assertEquals(300f, tallBox.top, 0.5f)
    }

    @Test
    fun nonSeamlessAndUniformCoverScales_fillCardWithCropThroughoutOpenAndClose() {
        val fit = 0.72f
        val crop = 0.94f
        assertEquals(crop, computeNonSeamlessCoverScale(fit, crop, 0f), 0.0001f)
        assertEquals(crop, computeNonSeamlessCoverScale(fit, crop, 0.14f), 0.0001f)
        assertEquals(crop, computeNonSeamlessCoverScale(fit, crop, 0.28f), 0.0001f)
        assertEquals(crop, computeNonSeamlessCoverScale(fit, crop, 0.85f), 0.0001f)
        assertEquals(crop, computeNonSeamlessCoverScale(fit, crop, 1.0f), 0.0001f)

        // Uniform scale matches ContentScale.Crop at square/wide slot and Fit when rect aspect matches base
        val slotScale = computeUniformCoverScaleForRect(rectW = 140f, rectH = 190f, baseW = 1080f, baseH = 1543f)
        assertEquals(140f / 1080f, slotScale, 0.0001f)
        val page0Scale = computeUniformCoverScaleForRect(rectW = 920f, rectH = 920f * 1543f / 1080f, baseW = 1080f, baseH = 1543f)
        assertEquals(920f / 1080f, page0Scale, 0.0001f)
    }

    @Test
    fun lerpHeroRect_interpolatesLinearlyAndClampsBounds() {
        val a = androidx.compose.ui.geometry.Rect(10f, 20f, 110f, 220f)
        val b = androidx.compose.ui.geometry.Rect(50f, 100f, 250f, 500f)
        val at0 = lerpHeroRect(a, b, -0.5f)
        val atHalf = lerpHeroRect(a, b, 0.5f)
        val at1 = lerpHeroRect(a, b, 1.5f)
        assertEquals(a, at0)
        assertEquals(30f, atHalf.left, 0.001f)
        assertEquals(60f, atHalf.top, 0.001f)
        assertEquals(180f, atHalf.right, 0.001f)
        assertEquals(360f, atHalf.bottom, 0.001f)
        assertEquals(b, at1)
    }

    @Test
    fun resolveSingleCoverTargetOnPage_supportsCoverAndFrontispiecePages_andRejectsMultiOrShortPages() {
        val coverPage0 = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "封面",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                PageElement.ImageSlice(
                    imageSrc = "sq-epub://book/cover.jpg",
                    yOffset = 0f,
                    height = 1700f,
                ),
            ),
            plainSnippet = "",
        )
        val target0 = resolveSingleCoverTargetOnPage(
            chapterIndex = 0,
            pageIndex = 0,
            page = coverPage0,
            horizontalMarginPx = 64,
            topMarginPx = 120,
            contentWidthPx = 952,
            contentHeightPx = 1800,
            fallbackCoverAspect = 0.70f,
            allowScrollCheck = true,
            imageAspectOverride = { 0.70f },
        )
        assertNotNull("Expected 1:1 target for chapterIndex=0 pageIndex=0 cover", target0)
        assertEquals(10f, target0!!.cornerRadiusDp, 0.01f)
        assertEquals("sq-epub://book/cover.jpg", target0.imageSrc)

        // Frontispiece chapter (e.g. chapterIndex=1 "插图") also resolves 1:1 target rect
        val frontispiecePage = coverPage0.copy(chapterIndex = 1, chapterTitle = "插图")
        val target1 = resolveSingleCoverTargetOnPage(
            chapterIndex = 1,
            pageIndex = 0,
            page = frontispiecePage,
            horizontalMarginPx = 64,
            topMarginPx = 120,
            contentWidthPx = 952,
            contentHeightPx = 1800,
            fallbackCoverAspect = 0.70f,
            allowScrollCheck = true,
            imageAspectOverride = { 0.70f },
        )
        assertNotNull("Expected 1:1 target for chapterIndex=1 single portrait illustration", target1)
        assertEquals(target0.rect, target1!!.rect)

        val shortImagePage = coverPage0.copy(
            elements = listOf(
                PageElement.ImageSlice(
                    imageSrc = "sq-epub://book/inline.jpg",
                    yOffset = 200f,
                    height = 300f,
                ),
            ),
        )
        assertNull(
            resolveSingleCoverTargetOnPage(
                chapterIndex = 0,
                pageIndex = 0,
                page = shortImagePage,
                horizontalMarginPx = 64,
                topMarginPx = 120,
                contentWidthPx = 952,
                contentHeightPx = 1800,
                fallbackCoverAspect = 0.70f,
            ),
        )

        val multiImagePage = coverPage0.copy(
            elements = listOf(
                PageElement.ImageSlice(imageSrc = "a.jpg", yOffset = 0f, height = 750f),
                PageElement.ImageSlice(imageSrc = "b.jpg", yOffset = 800f, height = 750f),
            ),
        )
        assertNull(
            resolveSingleCoverTargetOnPage(
                chapterIndex = 0,
                pageIndex = 0,
                page = multiImagePage,
                horizontalMarginPx = 64,
                topMarginPx = 120,
                contentWidthPx = 952,
                contentHeightPx = 1800,
                fallbackCoverAspect = 0.70f,
            ),
        )
    }

    @Test
    fun predictInitialCoverTargetForPage0_predictsColdCoverAndFrontispieceAtFrame0_andRejectsTextChapters() {
        val sampleChapters = listOf(
            com.squartor.reader.model.ReaderChapter(
                title = "封面",
                href = "Text/cover.xhtml",
                filePath = "sq-epub:///tmp/book.epub#Text/cover.xhtml",
                wordCount = null,
            ),
            com.squartor.reader.model.ReaderChapter(
                title = "插图",
                href = "Text/illust.xhtml",
                filePath = "sq-epub:///tmp/book.epub#Text/illust.xhtml",
                wordCount = null,
            ),
            com.squartor.reader.model.ReaderChapter(
                title = "第一章 猫猫与后宫",
                href = "Text/ch01.xhtml",
                filePath = "sq-epub:///tmp/book.epub#Text/ch01.xhtml",
                wordCount = 3400,
            ),
        )
        val coldBookOnCover = com.squartor.reader.model.BookEntry(
            id = "test-book-1",
            title = "药师少女的独语 第一卷",
            author = "日向夏",
            format = com.squartor.reader.model.BookFormat.epub,
            bookDir = "/tmp/book1",
            sourcePath = "/tmp/book1/book.epub",
            importedAtMillis = 1000L,
            chapters = sampleChapters,
            coverPath = "/tmp/book1/cover.jpg",
            currentChapterIndex = 0,
            currentPage = 0,
        )
        val predicted0 = com.squartor.reader.ui.reader.predictInitialCoverTargetForPage0(
            book = coldBookOnCover,
            horizontalMarginPx = 68,
            topMarginPx = 180,
            contentWidthPx = 944,
            contentHeightPx = 2040,
            coverAspect = 0.706f,
        )
        assertNotNull("Cold open on Chapter 0 cover must predict 1:1 target at frame 0", predicted0)

        val coldBookOnFrontispiece = coldBookOnCover.copy(currentChapterIndex = 1, currentPage = 0)
        val predicted1 = com.squartor.reader.ui.reader.predictInitialCoverTargetForPage0(
            book = coldBookOnFrontispiece,
            horizontalMarginPx = 68,
            topMarginPx = 180,
            contentWidthPx = 944,
            contentHeightPx = 2040,
            coverAspect = 0.706f,
        )
        assertNotNull("Cold open on Chapter 1 frontispiece ('插图') must predict 1:1 target at frame 0", predicted1)
        assertEquals(predicted0!!.rect, predicted1!!.rect)

        val coldBookOnBodyText = coldBookOnCover.copy(currentChapterIndex = 2, currentPage = 0)
        val predictedText = com.squartor.reader.ui.reader.predictInitialCoverTargetForPage0(
            book = coldBookOnBodyText,
            horizontalMarginPx = 68,
            topMarginPx = 180,
            contentWidthPx = 944,
            contentHeightPx = 2040,
            coverAspect = 0.706f,
        )
        assertNull("Body text chapter must not predict a cover target", predictedText)
    }

    @Test
    fun nonSeamlessCoverScale_staysCropFilledForBothOpenAndClose_zeroPaperBars() {
        val fit = 0.72f
        val crop = 0.94f
        for (t in listOf(0f, 0.15f, 0.5f, 0.85f, 0.95f, 1.0f)) {
            assertEquals("Open must stay crop-filled at t=$t", crop, computeNonSeamlessCoverScale(fit, crop, t, closing = false), 0.0001f)
            assertEquals("Close must stay crop-filled at t=$t", crop, computeNonSeamlessCoverScale(fit, crop, t, closing = true), 0.0001f)
        }
        // Clamps safely when crop < fit (degenerate input)
        assertEquals(fit, computeNonSeamlessCoverScale(fit, 0.50f, 0.5f, closing = false), 0.0001f)
    }

    @Test
    fun paperVisibility_handlesSeamlessAndNonSeamlessClosing_andLegacyRampWhenOpening() {
        assertEquals(0f, resolveHeroPaperVisibility(closing = false, tAvg = 0f, revealT = 1f), 0.0001f)
        assertEquals(1f, resolveHeroPaperVisibility(closing = false, tAvg = 0.12f, revealT = 0f), 0.0001f)
        // Seamless cover close: paper dissolves directly with revealT regardless of tAvg.
        assertEquals(0f, resolveHeroPaperVisibility(closing = true, tAvg = 0.9f, revealT = 0f, isSeamless = true), 0.0001f)
        assertEquals(1f, resolveHeroPaperVisibility(closing = true, tAvg = 0.05f, revealT = 1f, isSeamless = true), 0.0001f)
        val midSeamless = resolveHeroPaperVisibility(closing = true, tAvg = 0.5f, revealT = 0.5f, isSeamless = true)
        assertTrue(midSeamless > 0.4f && midSeamless < 0.6f)
        // Non-seamless text close: paper stays 1.0 across text dissolve (0.88->0.48) and cover fade-in (0.72->0.36),
        // then fades smoothly out (0.36->0.12) once the cover is 100% opaque.
        assertEquals(1f, resolveHeroPaperVisibility(closing = true, tAvg = 0.90f, revealT = 0f, isSeamless = false), 0.0001f)
        assertEquals(1f, resolveHeroPaperVisibility(closing = true, tAvg = 0.48f, revealT = 0f, isSeamless = false), 0.0001f)
        assertEquals(1f, resolveHeroPaperVisibility(closing = true, tAvg = 0.36f, revealT = 0f, isSeamless = false), 0.0001f)
        val midPaperFade = resolveHeroPaperVisibility(closing = true, tAvg = 0.24f, revealT = 0f, isSeamless = false)
        assertTrue("Mid paper fade at 0.24 should be ~0.5: $midPaperFade", midPaperFade > 0.4f && midPaperFade < 0.6f)
        assertEquals(0f, resolveHeroPaperVisibility(closing = true, tAvg = 0.12f, revealT = 0f, isSeamless = false), 0.0001f)
        assertEquals(0f, resolveHeroPaperVisibility(closing = true, tAvg = 0.0f, revealT = 0f, isSeamless = false), 0.0001f)
    }

    @Test
    fun nonSeamlessOpenCoverAlpha_alwaysDissolvesIntoReaderPaper_neverStallsUnderStatusBar() {
        assertEquals(1f, computeNonSeamlessHeroCoverAlpha(closing = false, tAvg = 0f), 0.0001f)
        assertEquals(1f, computeNonSeamlessHeroCoverAlpha(closing = false, tAvg = 0.22f), 0.0001f)
        // Paper must already be 100% opaque before cover starts dissolving.
        assertEquals(1f, resolveHeroPaperVisibility(closing = false, tAvg = 0.22f, revealT = 0f, isSeamless = false), 0.0001f)
        val mid = computeNonSeamlessHeroCoverAlpha(closing = false, tAvg = 0.45f)
        assertEquals(0.5f, mid, 0.01f)
        assertEquals(0f, computeNonSeamlessHeroCoverAlpha(closing = false, tAvg = 0.68f), 0.0001f)
        assertEquals(0f, computeNonSeamlessHeroCoverAlpha(closing = false, tAvg = 1.0f), 0.0001f)
        var prev = 1.01f
        for (i in 0..100) {
            val a = computeNonSeamlessHeroCoverAlpha(closing = false, tAvg = i / 100f)
            assertTrue("Non-seamless open cover alpha must be monotonically non-increasing at t=${i / 100f}", a <= prev + 1e-6f)
            prev = a
        }
    }

    @Test
    fun nonSeamlessCloseCurves_dissolveTextBeforeCardCoverReturns_zeroFullScreenCoverFlash() {
        // Near full-screen (1.0 -> 0.88): full text, zero cover, solid paper.
        assertEquals(1f, computeNonSeamlessReaderContentAlpha(closing = true, tAvg = 1.0f, revealT = 1f), 0.0001f)
        assertEquals(1f, computeNonSeamlessReaderContentAlpha(closing = true, tAvg = 0.88f, revealT = 1f), 0.0001f)
        assertEquals(0f, computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = 1.0f), 0.0001f)
        assertEquals(0f, computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = 0.72f), 0.0001f)
        // Early text dissolve (0.72): text still prominent (~0.65), cover still 0 (no giant full-screen cropped cover!).
        val textAt72 = computeNonSeamlessReaderContentAlpha(closing = true, tAvg = 0.72f, revealT = 1f)
        assertTrue("Text at t=0.72 should still be visible (~0.65): $textAt72", textAt72 in 0.60f..0.70f)
        // Mid cross-dissolve (0.50): cover has already strongly emerged over solid paper (zero empty-paper dip!).
        val coverAt50 = computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = 0.50f)
        assertTrue("Cover at t=0.50 should already be >= 0.60 (no empty-paper dip): $coverAt50", coverAt50 >= 0.60f)
        // Text completely dissolved at 0.48 while cover is already well established.
        assertEquals(0f, computeNonSeamlessReaderContentAlpha(closing = true, tAvg = 0.48f, revealT = 1f), 0.0001f)
        val coverAt48 = computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = 0.48f)
        assertTrue("Cover should be strong at t=0.48: $coverAt48", coverAt48 in 0.70f..0.80f)
        // Verify zero empty-paper valley across entire close trajectory [0.0 .. 1.0].
        for (i in 0..100) {
            val t = i / 100f
            val combined = computeNonSeamlessReaderContentAlpha(closing = true, tAvg = t, revealT = 1f) +
                computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = t)
            assertTrue("Empty-paper valley at t=$t: combined=$combined", combined >= 0.45f)
        }
        // Cover reaches 1.0 by t=0.36 (before paper starts fading) and stays 1.0 to landing.
        assertEquals(1f, computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = 0.36f), 0.0001f)
        assertEquals(1f, computeNonSeamlessHeroCoverAlpha(closing = true, tAvg = 0.0f), 0.0001f)
        // Aborted cold open (revealT = 0) never flashes unready text on close.
        assertEquals(0f, computeNonSeamlessReaderContentAlpha(closing = true, tAvg = 0.90f, revealT = 0f), 0.0001f)
        assertEquals(0f, computeNonSeamlessReaderContentAlpha(closing = false, tAvg = 0.90f, revealT = 0f), 0.0001f)
        assertEquals(1f, computeNonSeamlessReaderContentAlpha(closing = false, tAvg = 0.90f, revealT = 1f), 0.0001f)
    }

    @Test
    fun heroShadowVisibility_isContinuousWithoutHardThreshold() {
        assertEquals(0f, resolveHeroShadowVisibility(0f), 0.0001f)
        assertTrue(resolveHeroShadowVisibility(0.3f) < 0.15f)
        assertEquals(1f, resolveHeroShadowVisibility(3f), 0.0001f)
        assertEquals(1f, resolveHeroShadowVisibility(40f), 0.0001f)
        var prev = -1f
        for (i in 0..60) {
            val v = resolveHeroShadowVisibility(i * 0.1f)
            assertTrue(v >= prev)
            prev = v
        }
    }

    @Test
    fun heroFrameGeometry_reusesResultOnlyWhileInputsAreUnchangedAndFresh() {
        val g = HeroFrameGeometry()
        assertEquals(false, g.isFresh(0.5f, 0.5f, 0f, 0f, 1f, true, null, 0L))
        g.stamp(0.5f, 0.5f, 0f, 0f, 1f, true, null, 1_000L, hasSeamless = false)
        assertEquals(true, g.isFresh(0.5f, 0.5f, 0f, 0f, 1f, true, null, 2_000L))
        assertEquals(false, g.isFresh(0.51f, 0.5f, 0f, 0f, 1f, true, null, 2_000L))
        assertEquals(false, g.isFresh(0.5f, 0.5f, 0f, 0f, 0.9f, true, null, 2_000L))
        assertEquals(false, g.isFresh(0.5f, 0.5f, 0f, 0f, 1f, true, null, 20_000_000L))
        assertEquals(HERO_GEOMETRY_SIZE, g.data.size)
    }

    @Test
    fun prebakedOuterShadow_resolvesExactRatioForCardsSheetsPillsAndCircularOrbs() {
        // Fallback / negative corner radius -> default OUTER_PAD / INNER_R
        val fallback = PrebakedOuterShadow.resolveQuantizedPatchGeometry(spreadPx = 30f, cornerRadiusPx = -1f)
        assertEquals(PrebakedOuterShadow.OUTER_PAD, fallback.first)
        assertEquals(PrebakedOuterShadow.INNER_R, fallback.second)

        // (a) Sharp / book cover: 12dp corner, 20dp spread (ratio = 0.60)
        val (coverPad, coverR) = PrebakedOuterShadow.resolveQuantizedPatchGeometry(spreadPx = 60f, cornerRadiusPx = 36f)
        assertEquals(PrebakedOuterShadow.OUTER_PAD, coverPad)
        val coverRatio = coverR.toFloat() / coverPad.toFloat()
        assertTrue("Cover ratio expected ~0.60 within 15%, got $coverRatio", kotlin.math.abs(coverRatio - 0.60f) / 0.60f <= 0.15f)

        // (b) Reader sheet: 28dp corner, 26dp spread (ratio = 1.077)
        val (sheetPad, sheetR) = PrebakedOuterShadow.resolveQuantizedPatchGeometry(spreadPx = 78f, cornerRadiusPx = 84f)
        val sheetRatio = sheetR.toFloat() / sheetPad.toFloat()
        val expectedSheetRatio = 28f / 26f
        assertTrue(
            "Reader sheet ratio expected ~$expectedSheetRatio within 10%, got $sheetRatio (pad=$sheetPad, r=$sheetR)",
            kotlin.math.abs(sheetRatio - expectedSheetRatio) / expectedSheetRatio <= 0.10f,
        )

        // (c) Fig 3 — Dock selected pill: 25dp corner, 6dp spread (ratio = 4.17:1; must NOT clamp to 1.67!)
        val (pillPad, pillR) = PrebakedOuterShadow.resolveQuantizedPatchGeometry(spreadPx = 18f, cornerRadiusPx = 75f)
        val pillRatio = pillR.toFloat() / pillPad.toFloat()
        val expectedPillRatio = 25f / 6f
        assertTrue(
            "Dock selected pill ratio expected ~$expectedPillRatio within 10%, got $pillRatio (pad=$pillPad, r=$pillR)",
            kotlin.math.abs(pillRatio - expectedPillRatio) / expectedPillRatio <= 0.10f,
        )

        // (d) Fig 1 — Reader Dock circular orb: 27dp corner, 10dp spread (ratio = 2.70:1)
        val (orbPad, orbR) = PrebakedOuterShadow.resolveQuantizedPatchGeometry(spreadPx = 30f, cornerRadiusPx = 81f)
        val orbRatio = orbR.toFloat() / orbPad.toFloat()
        val expectedOrbRatio = 27f / 10f
        assertTrue(
            "Reader Dock orb ratio expected ~$expectedOrbRatio within 10%, got $orbRatio (pad=$orbPad, r=$orbR)",
            kotlin.math.abs(orbRatio - expectedOrbRatio) / expectedOrbRatio <= 0.10f,
        )

        // (e) Extreme 8:1 cap stays safely bounded (outerPad >= 6)
        val (extremePad, extremeR) = PrebakedOuterShadow.resolveQuantizedPatchGeometry(spreadPx = 10f, cornerRadiusPx = 120f)
        assertTrue("Extreme pill outerPad must clamp >= 6, got $extremePad", extremePad >= 6)
        assertEquals(8f, extremeR.toFloat() / extremePad.toFloat(), 0.01f)
    }

    @Test
    fun computeOptimizedVitroBlurDp_followsSmoothIos27ClearToTintedOpticalCurve() {
        val densities = listOf(2.0f, 2.625f, 2.75f, 3.0f, 3.5f)

        for (density in densities) {
            for (variant in Ios27GlassVariant.entries) {
                // powerSave == true -> exact 0.dp
                assertEquals(
                    0f,
                    computeOptimizedVitroBlurDp(0.5f, variant, density, powerSave = true).value,
                    0.0001f,
                )
                // blur == 0.0 -> exact 0.dp pure crystal Clear glass
                assertEquals(
                    0f,
                    computeOptimizedVitroBlurDp(0f, variant, density, powerSave = false).value,
                    0.0001f,
                )

                // LiquidGlass follows smooth C1 iOS 26 optical micro-blur (0dp -> ~2.4dp at 50% -> <=6.4dp at 100%);
                // FrostedGlass follows the smooth C1 silky curve across 0%..100%.
                var prevLiquidDp = 0f
                var prevFrostedDp = 0f
                for (pct in 1..100) {
                    val blur = pct / 100f
                    val liquidDp = computeOptimizedVitroBlurDp(
                        blurLevel = blur,
                        variant = variant,
                        density = density,
                        powerSave = false,
                        material = com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                    ).value
                    val liquidDelta = liquidDp - prevLiquidDp
                    assertTrue(
                        "LiquidGlass $variant blur must be monotonic at pct=$pct: $liquidDp < $prevLiquidDp",
                        liquidDelta >= -1e-5f,
                    )
                    assertTrue(
                        "LiquidGlass $variant blur step too large at pct=$pct: delta=$liquidDelta",
                        liquidDelta <= 0.12f,
                    )
                    assertTrue(
                        "LiquidGlass $variant blur must stay <= 6.4dp at pct=$pct: $liquidDp",
                        liquidDp <= 6.4001f,
                    )
                    prevLiquidDp = liquidDp

                    val frostedDp = computeOptimizedVitroBlurDp(
                        blurLevel = blur,
                        variant = variant,
                        density = density,
                        powerSave = false,
                        material = com.squartor.reader.model.SurfaceMaterialMode.frostedGlass,
                    ).value
                    val stepDelta = frostedDp - prevFrostedDp
                    if (pct > 1) {
                        assertTrue(
                            "FrostedGlass blur dp must be monotonically non-decreasing at pct=$pct variant=$variant: $frostedDp < $prevFrostedDp",
                            stepDelta >= -1e-5f,
                        )
                        assertTrue(
                            "FrostedGlass blur slider jump too large at pct=$pct variant=$variant: delta=$stepDelta dp",
                            stepDelta <= 0.10f,
                        )
                    }
                    assertTrue(
                        "FrostedGlass blur dp must stay <= 4.0dp at pct=$pct variant=$variant: $frostedDp",
                        frostedDp <= 4.0001f,
                    )
                    prevFrostedDp = frostedDp
                }
            }
        }
    }

    @Test
    fun computeNonSeamlessLoadingAwareCoverAlpha_holdsCalmlyWhileLoadingThenCrossfades() {
        // While opening and content is still loading (revealT = 0f), cover stays 100% opaque
        // in its centered showcase frame regardless of flight progress.
        assertEquals(1f, computeNonSeamlessLoadingAwareCoverAlpha(closing = false, tAvg = 0.0f, revealT = 0f), 1e-5f)
        assertEquals(1f, computeNonSeamlessLoadingAwareCoverAlpha(closing = false, tAvg = 0.5f, revealT = 0f), 1e-5f)
        assertEquals(1f, computeNonSeamlessLoadingAwareCoverAlpha(closing = false, tAvg = 1.0f, revealT = 0f), 1e-5f)

        // As revealT progresses 0 -> 1 once content is ready, cover crossfades smoothly 1 -> 0.
        val midAlpha = computeNonSeamlessLoadingAwareCoverAlpha(closing = false, tAvg = 1.0f, revealT = 0.5f)
        assertEquals(0.5f, midAlpha, 0.05f)
        assertEquals(0f, computeNonSeamlessLoadingAwareCoverAlpha(closing = false, tAvg = 1.0f, revealT = 1.0f), 1e-5f)

        // Closing trajectory remains driven by hero flight curve.
        assertEquals(0f, computeNonSeamlessLoadingAwareCoverAlpha(closing = true, tAvg = 1.0f, revealT = 1.0f), 1e-5f)
        assertEquals(1f, computeNonSeamlessLoadingAwareCoverAlpha(closing = true, tAvg = 0.0f, revealT = 1.0f), 1e-5f)
    }
}
