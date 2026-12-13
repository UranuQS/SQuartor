package com.squartor.reader.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.text.TextPaint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.AudiobookPlayerManager
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.LightWaterfallFilter
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.computeWaterfallColorWashPalette
import com.squartor.reader.ui.reader.ComposedPage
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderGlassColors
import com.squartor.reader.ui.reader.ReaderScreen
import com.squartor.reader.ui.reader.ReaderSettingsFloatingPanel
import com.squartor.reader.ui.reader.ReaderTypographyDragDraft
import com.squartor.reader.ui.reader.StaticLayoutPageCanvas
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h900dp")
class BugfixAndPerformanceRegressionPart2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleLightPalettes() = listOf(
        buildPaletteFromSeed(Color(0xFF7B61FF), isLight = true, label = "壁纸", id = AppThemeId.wallpaper),
        buildPaletteFromSeed(Color(0xFF3E7BFA), isLight = true, label = "深蓝", id = AppThemeId.blue),
        buildPaletteFromSeed(Color(0xFF9C4D63), isLight = true, label = "酒红", id = AppThemeId.wine),
    )

    // ==================== Item 1: Borderless Dock Selected Pill ====================

    private fun verifyFullscreenChapterFlipSyncsFreshHudOnReopen(flowMode: ReadingFlowMode) {
        val sampleBook = BookEntry(
            id = "reader_chrome_sync_${flowMode.name}",
            title = "性能回归测试集",
            author = "测试作者",
            format = BookFormat.epub,
            bookDir = "",
            sourcePath = "",
            importedAtMillis = 1000L,
            chapters = listOf(
                ReaderChapter(title = "第一章 初见", href = "ch1.xhtml", filePath = ""),
                ReaderChapter(title = "第二章 重逢", href = "ch2.xhtml", filePath = ""),
            ),
        )
        val palette = darkAppPalettes[AppThemeId.blue]!!
        val style = ReadingStyle(appTheme = AppThemeId.blue, readingFlow = flowMode, fontSize = 20f)
        val reportedChapters = mutableListOf<Int>()

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    ReaderScreen(
                        book = sampleBook,
                        style = style,
                        palette = palette,
                        loadChapterBlocks = { _, chIdx ->
                            listOf(
                                ReaderBlockItem(kind = "h1", text = if (chIdx == 0) "第一章 初见" else "第二章 重逢"),
                                ReaderBlockItem(kind = "p", text = "第${chIdx + 1}章短正文，保证单页即可翻入下一章。"),
                            )
                        },
                        loadImageBytes = { null },
                        onProgressChanged = { ch, _, _, _ ->
                            reportedChapters += ch
                        },
                        onUpdateStyle = {},
                        onToggleBookmark = {},
                        onRemoveBookmark = {},
                        onSaveImageToGallery = { _, _ -> },
                        onBack = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.mainClock.advanceTimeBy(50L)
            reportedChapters.any { it == 0 }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()

        // Cross from Chapter 0 -> Chapter 1 in fullscreen while HUD is hidden (ReaderChromeDisplaySnapshot frozen)
        composeRule.onRoot().performTouchInput {
            if (flowMode == ReadingFlowMode.curl) {
                click(Offset(width * 0.88f, height * 0.50f))
            } else {
                swipeLeft(startX = width * 0.85f, endX = width * 0.15f, durationMillis = 180L)
            }
        }
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.mainClock.advanceTimeBy(50L)
            reportedChapters.any { it == 1 }
        }
        composeRule.waitForIdle()

        // Open HUD via center tap: Chrome must immediately display fresh "第二章 重逢" instead of stale "第一章 初见"
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("第二章 重逢").assertIsDisplayed()
        assertTrue(
            "Deferred onProgressChanged must report chapter 1 after crossing chapters in $flowMode mode, got $reportedChapters",
            reportedChapters.any { it == 1 },
        )
    }

    @Test
    fun precisionSlider_unmountingMidDragStillFiresOnFinishedInFinally() {
        val palette = sampleLightPalettes().first()
        var dragStarted = 0
        var finishedCount = 0
        var mounted by mutableStateOf(true)

        composeRule.setContent {
            var sliderVal by remember { mutableStateOf(18f) }
            Box(modifier = Modifier.width(320.dp)) {
                if (mounted) {
                    Ios27PrecisionSlider(
                        value = sliderVal,
                        onValueChange = { sliderVal = it },
                        onValueChangeFinished = { finishedCount++ },
                        palette = palette,
                        valueRange = 14f..32f,
                        accentColor = palette.accentText,
                        step = 1f,
                        continuousWhileDragging = true,
                        onDragStart = { dragStarted++ },
                        isDarkOverride = false,
                        modifier = Modifier.testTag("cancelSlider"),
                    )
                }
            }
        }

        // Start dragging without lifting pointer, then unmount (cancels pointerInput coroutine mid-drag)
        composeRule.onNodeWithTag("cancelSlider").performTouchInput {
            down(center)
            moveBy(Offset(24f, 0f))
        }
        composeRule.waitForIdle()
        assertEquals(1, dragStarted)
        assertEquals(0, finishedCount)

        mounted = false
        composeRule.waitForIdle()
        assertEquals(
            "Cancelling/unmounting mid-drag must still invoke onValueChangeFinished so drag state never wedges",
            1,
            finishedCount,
        )
    }

    @Test
    fun audiobookPlayerManager_pausedPrepareKeepsStripInactiveHandlesPlayDuringLoadAndSkipsEmptyFrontMatter() {
        val context = RuntimeEnvironment.getApplication()
        val tempDir = File(context.cacheDir, "audiobook_deep_${System.nanoTime()}").apply { mkdirs() }
        val txtFile = File(tempDir, "multi.txt")
        val ch0 = "   \n"
        val ch1 = "\n\n"
        val ch2 = "第三章 真正正文开始。这是一段可朗读的完整句子！"
        val fullBytes = (ch0 + ch1 + ch2).toByteArray()
        txtFile.writeBytes(fullBytes)
        val b0 = ch0.toByteArray().size
        val b1 = ch1.toByteArray().size
        val b2 = ch2.toByteArray().size
        val book = BookEntry(
            id = "book_front_matter",
            title = "插画封面测试书",
            author = "测试作者",
            format = BookFormat.txt,
            bookDir = tempDir.absolutePath,
            sourcePath = txtFile.absolutePath,
            importedAtMillis = 1000L,
            chapters = listOf(
                ReaderChapter(title = "封面", href = "c0", filePath = txtFile.absolutePath, anchor = "0:$b0"),
                ReaderChapter(title = "彩插", href = "c1", filePath = txtFile.absolutePath, anchor = "$b0:${b0 + b1}"),
                ReaderChapter(title = "第三章", href = "c2", filePath = txtFile.absolutePath, anchor = "${b0 + b1}:${b0 + b1 + b2}"),
            ),
        )

        val manager = AudiobookPlayerManager(context)
        try {
            // 1. Open on empty chapter 0 with autoPlay=false: must skip BOTH empty front-matter chapters
            //    and land paused on chapter 2 while keeping bottom capsule TTS state inactive!
            manager.startBook(book = book, chapterIndex = 0, autoPlay = false)
            val deadline1 = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < deadline1 && (manager.state.value.isLoading || manager.state.value.sentences.isEmpty())) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20L)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val prepared = manager.state.value
            assertEquals("Multi-chapter empty front-matter must skip to ch2 even when autoPlay=false", 2, prepared.chapterIndex)
            assertFalse("Must stay paused when autoPlay=false", prepared.isPlaying)
            assertFalse("hasStartedPlayback must stay false", prepared.hasStartedPlayback)
            assertFalse(
                "Reader bottom capsule must NOT flip into active TTS mode before user presses Play",
                prepared.toTtsPlaybackStateFor(book.id).active,
            )

            // 2. Pressing Play marks hasStartedPlayback=true and exposes active TTS controls on bottom capsule
            manager.play()
            val playing = manager.state.value
            assertTrue(playing.isPlaying)
            assertTrue(playing.hasStartedPlayback)
            assertTrue(playing.toTtsPlaybackStateFor(book.id).active)

            // 3. Pausing AFTER playback started keeps bottom capsule active (mini controls)
            manager.pause()
            val pausedAfterPlay = manager.state.value
            assertFalse(pausedAfterPlay.isPlaying)
            assertTrue(pausedAfterPlay.hasStartedPlayback)
            assertTrue(pausedAfterPlay.toTtsPlaybackStateFor(book.id).active)

            // 4. Tapping Play while isLoading=true (immediately after startBook(autoPlay=false)) must auto-start once loaded
            manager.stop()
            manager.startBook(book = book, chapterIndex = 2, autoPlay = false)
            assertTrue(manager.state.value.isLoading)
            manager.togglePlayPause() // user tapped Play while chapter is still loading
            val deadline2 = System.currentTimeMillis() + 3000L
            while (System.currentTimeMillis() < deadline2 && manager.state.value.isLoading) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(20L)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertTrue("Tapping Play during isLoading must start playback once chapter loads", manager.state.value.isPlaying)
            assertTrue(manager.state.value.hasStartedPlayback)
        } finally {
            manager.release()
            tempDir.deleteRecursively()
        }
    }

    // ==================== Item 6 (Round 2): Pre-baked Waterfall LUT, Zero-FBO Image Pages & Reader Chrome Sync ====================

    @Test
    fun waterfallGradientMapLut_matchesAgslFormulaWithinOneLsbAcrossAllLumaAndThemes() {
        val palettes = sampleLightPalettes() + darkAppPalettes.values.take(3)
        val filters = listOf(LightWaterfallFilter.duotone, LightWaterfallFilter.tritone)

        for (palette in palettes) {
            val wash = computeWaterfallColorWashPalette(palette.primary, palette.isLight)
            for (filter in filters) {
                val (cS, cM, cH, midPos) = if (filter == LightWaterfallFilter.duotone) {
                    arrayOf(wash.duotoneShadow, wash.duotoneMid, wash.duotoneHighlight, 0.54f)
                } else {
                    arrayOf(wash.tritoneShadow, wash.tritoneMid, wash.tritoneHighlight, 0.46f)
                }
                val sCol = cS as Color
                val mCol = cM as Color
                val hCol = cH as Color
                val mPos = midPos as Float
                val lut = CoverAssetCache.buildWaterfallGradientMapLut(sCol, mCol, hCol, mPos)
                assertEquals(256, lut.size)

                // Compare every 0..255 luma entry against exact WATERFALL_GRADIENT_MAP_AGSL math
                for (i in 0..255) {
                    val rawLuma = i / 255f
                    val agslLuma = ((rawLuma - 0.5f) * 1.04f + 0.5f).coerceIn(0f, 1f)
                    val t = if (agslLuma < mPos) agslLuma / mPos.coerceAtLeast(0.01f) else (agslLuma - mPos) / (1f - mPos).coerceAtLeast(0.01f)
                    val a = if (agslLuma < mPos) sCol else mCol
                    val b = if (agslLuma < mPos) mCol else hCol
                    val expR = ((a.red + (b.red - a.red) * t) * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val expG = ((a.green + (b.green - a.green) * t) * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val expB = ((a.blue + (b.blue - a.blue) * t) * 255f + 0.5f).toInt().coerceIn(0, 255)

                    val actual = lut[i]
                    val actR = (actual ushr 16) and 0xFF
                    val actG = (actual ushr 8) and 0xFF
                    val actB = actual and 0xFF
                    assertTrue(
                        "LUT R mismatch at luma=$i (${palette.id}, $filter): exp=$expR act=$actR",
                        abs(expR - actR) <= 1,
                    )
                    assertTrue(
                        "LUT G mismatch at luma=$i (${palette.id}, $filter): exp=$expG act=$actG",
                        abs(expG - actG) <= 1,
                    )
                    assertTrue(
                        "LUT B mismatch at luma=$i (${palette.id}, $filter): exp=$expB act=$actB",
                        abs(expB - actB) <= 1,
                    )
                }

                // Test bitmap pixel transform: transparent corner, neutral 0xFF808080, black, white, semi-transparent AA edge
                val src = Bitmap.createBitmap(5, 1, Bitmap.Config.ARGB_8888)
                src.setPixels(
                    intArrayOf(
                        0x00123456, // transparent corner
                        0xFF808080.toInt(), // neutral grey backdrop
                        0xFF000000.toInt(), // pure black
                        0xFFFFFFFF.toInt(), // pure white
                        0x80C06030.toInt(), // semi-transparent AA border
                    ),
                    0,
                    5,
                    0,
                    0,
                    5,
                    1,
                )
                val dst = CoverAssetCache.applyWaterfallGradientMapLutToBitmap(src, lut)
                try {
                    assertTrue("Baked gradient tile must enable mipmaps for tilted downscaling", dst.hasMipMap())
                    val out = IntArray(5)
                    dst.getPixels(out, 0, 5, 0, 0, 5, 1)
                    assertEquals("Transparent pixel must remain fully transparent", 0, out[0] ushr 24)
                    assertEquals(
                        "Neutral grey 0xFF808080 must match lut[128] exactly",
                        0xFF000000.toInt() or lut[128],
                        out[1],
                    )
                    assertEquals("Pure black must map to lut[0]", 0xFF000000.toInt() or lut[0], out[2])
                    assertEquals("Pure white must map to lut[255]", 0xFF000000.toInt() or lut[255], out[3])
                    val aaAlpha = (out[4] ushr 24) and 0xFF
                    assertTrue("Semi-transparent AA pixel must preserve alpha ~128, got $aaAlpha", abs(aaAlpha - 128) <= 1)
                } finally {
                    src.recycle()
                    dst.recycle()
                }
            }
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun drawDiagonalCoverWaterfallToCanvas_handlesAllFiltersEmptyBooksAndEdgeDimensionsSafely() {
        val lightPalette = sampleLightPalettes().first()
        val darkPalette = darkAppPalettes.values.first()
        val bmp = Bitmap.createBitmap(120, 200, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bmp)
        try {
            // 1. Zero / tiny dimensions must never throw
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = canvas,
                w = 0f,
                h = 0f,
                bookIds = emptyList(),
                flowTimeSeconds = 0f,
                isLight = true,
                bgColor = lightPalette.background,
                washSeedColor = lightPalette.primary,
                filterMode = LightWaterfallFilter.duotone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = canvas,
                w = 1f,
                h = 1f,
                bookIds = listOf("nonexistent_book"),
                flowTimeSeconds = 1.5f,
                isLight = false,
                bgColor = darkPalette.background,
                washSeedColor = darkPalette.primary,
                filterMode = LightWaterfallFilter.tritone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )

            // 2. Duotone LUT with skipFullClear=false must paint neutral LUT[128] in top 0..0.675h and bgColor below
            val wash = computeWaterfallColorWashPalette(lightPalette.primary, true)
            val expectedLut = CoverAssetCache.buildWaterfallGradientMapLut(
                wash.duotoneShadow,
                wash.duotoneMid,
                wash.duotoneHighlight,
                0.54f,
            )
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = canvas,
                w = 120f,
                h = 200f,
                bookIds = emptyList(),
                flowTimeSeconds = 3.2f,
                isLight = true,
                bgColor = lightPalette.background,
                skipFullClear = false,
                washSeedColor = lightPalette.primary,
                filterMode = LightWaterfallFilter.duotone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )
            assertEquals(
                "Top waterfall gap must equal pre-baked neutral LUT[128]",
                0xFF000000.toInt() or expectedLut[128],
                bmp.getPixel(60, 40),
            )
            assertEquals(
                "Below waterfallBottomY (0.675h) must clear to palette.background when skipFullClear=false",
                lightPalette.background.toArgb(),
                bmp.getPixel(60, 180),
            )

            // 3. Exercise every LightWaterfallFilter in both Light & Dark modes
            for (palette in listOf(lightPalette, darkPalette)) {
                for (filter in LightWaterfallFilter.entries) {
                    CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                        canvas = canvas,
                        w = 120f,
                        h = 200f,
                        bookIds = listOf("missing_1", "missing_2"),
                        flowTimeSeconds = 12.4f,
                        isLight = palette.isLight,
                        bgColor = palette.background,
                        skipFullClear = true,
                        washSeedColor = palette.primary,
                        filterMode = filter,
                        useAgslGradientMap = filter == LightWaterfallFilter.duotone || filter == LightWaterfallFilter.tritone,
                        skipScrimOverlay = true,
                    )
                }
            }
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun staticLayoutPageCanvas_rendersImageOnlyEmptyAndTextPagesWithoutCrashing() {
        val style = ReadingStyle(fontSize = 18f)
        val bodyPaint = TextPaint().apply { textSize = 54f }
        val titlePaint = TextPaint().apply { textSize = 68f }

        val imageOnlyPage = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "彩插",
            pageIndex = 0,
            totalPagesInChapter = 2,
            elements = listOf(
                PageElement.ImageSlice(
                    imageSrc = "manga_page_001.jpg",
                    yOffset = 80f,
                    height = 960f,
                ),
            ),
            plainSnippet = "",
        )
        val emptyPage = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "空白页",
            pageIndex = 1,
            totalPagesInChapter = 2,
            elements = emptyList(),
            plainSnippet = "",
        )
        val textPage = ComposedPage(
            chapterIndex = 1,
            chapterTitle = "第一章",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                PageElement.TextSlice(
                    text = "正文第一段测试内容，用于验证从纯图页切换回文字页时文本层正常恢复。",
                    isTitle = false,
                    yOffset = 0f,
                    height = 120f,
                    startCharOffset = 0,
                    endCharOffset = 34,
                ),
            ),
            plainSnippet = "正文第一段测试内容",
            startCharOffset = 0,
            endCharOffset = 34,
        )

        var activePage by mutableStateOf(imageOnlyPage)
        composeRule.setContent {
            Box(modifier = Modifier.size(390.dp, 844.dp)) {
                StaticLayoutPageCanvas(
                    page = activePage,
                    style = style,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    mutedColor = Color.Gray,
                    horizontalMarginPx = 48,
                    topMarginPx = 64,
                    contentWidthPx = 900,
                    loadImageBytes = { null },
                    onImageTapRootX = {},
                    onImageLongPress = { _, _ -> },
                    cacheTextLayer = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        // Switch image-only -> empty -> text+cached layer -> image-only
        activePage = emptyPage
        composeRule.waitForIdle()

        activePage = textPage
        composeRule.waitForIdle()

        activePage = imageOnlyPage
        composeRule.waitForIdle()
    }

    @Test
    fun readerScreen_slideMode_fullscreenChapterFlipSyncsFreshHudOnReopen() {
        verifyFullscreenChapterFlipSyncsFreshHudOnReopen(ReadingFlowMode.slide)
    }

    @Test
    fun readerScreen_curlMode_fullscreenChapterFlipSyncsFreshHudOnReopen() {
        verifyFullscreenChapterFlipSyncsFreshHudOnReopen(ReadingFlowMode.curl)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun waterfallGradientTileCache_invalidatesOnCoverChangeAndRetainsLightDarkPair() {
        val context = RuntimeEnvironment.getApplication()
        val tempDir = File(context.cacheDir, "wf_grad_test_${System.nanoTime()}").apply { mkdirs() }
        val coverWhite = File(tempDir, "cover_white.png")
        val coverBlack = File(tempDir, "cover_black.png")
        val bWhite = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFFFF.toInt()) }
        val bBlack = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF000000.toInt()) }
        coverWhite.outputStream().use { bWhite.compress(Bitmap.CompressFormat.PNG, 100, it) }
        coverBlack.outputStream().use { bBlack.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bWhite.recycle()
        bBlack.recycle()

        val lightPalette = sampleLightPalettes().first()
        val darkPalette = darkAppPalettes.values.first()
        val canvasBmp1 = Bitmap.createBitmap(180, 320, Bitmap.Config.ARGB_8888)
        val canvasBmp2 = Bitmap.createBitmap(180, 320, Bitmap.Config.ARGB_8888)
        fun runSuspendingPumpingMainLooper(block: suspend () -> Unit) {
            val done = java.util.concurrent.CountDownLatch(1)
            val err = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
            val thread = Thread {
                try {
                    kotlinx.coroutines.runBlocking { block() }
                } catch (t: Throwable) {
                    err.set(t)
                } finally {
                    done.countDown()
                }
            }
            thread.start()
            val deadline = System.currentTimeMillis() + 8000L
            while (done.count > 0 && System.currentTimeMillis() < deadline) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(10L)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertEquals("Async cache operation timed out", 0L, done.count)
            err.get()?.let { throw it }
        }

        try {
            val bookId = "wf_cover_swap_${System.nanoTime()}"
            val bookWhite = BookEntry(
                id = bookId,
                title = "白封测试",
                author = "测试",
                format = BookFormat.epub,
                bookDir = tempDir.absolutePath,
                sourcePath = "",
                coverPath = coverWhite.absolutePath,
                importedAtMillis = 1000L,
                chapters = emptyList(),
            )
            runSuspendingPumpingMainLooper {
                CoverAssetCache.setActiveWaterfallGradientTarget(
                    washSeedColor = lightPalette.primary,
                    filterMode = LightWaterfallFilter.duotone,
                    isLight = true,
                )
                CoverAssetCache.ensureLoaded(bookWhite)
                CoverAssetCache.prewarmWaterfallGradientTiles(
                    bookIds = listOf(bookId),
                    washSeedColor = lightPalette.primary,
                    filterMode = LightWaterfallFilter.duotone,
                    isLight = true,
                )
                CoverAssetCache.prewarmWaterfallGradientTiles(
                    bookIds = listOf(bookId),
                    washSeedColor = darkPalette.primary,
                    filterMode = LightWaterfallFilter.tritone,
                    isLight = false,
                )
            }
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = AndroidCanvas(canvasBmp1),
                w = 180f,
                h = 320f,
                bookIds = listOf(bookId),
                flowTimeSeconds = 0f,
                isLight = true,
                bgColor = lightPalette.background,
                skipFullClear = false,
                washSeedColor = lightPalette.primary,
                filterMode = LightWaterfallFilter.duotone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )

            // Replace cover with pure black image -> gradient tile cache must invalidate cleanly (no stale white tile!)
            val bookBlack = bookWhite.copy(coverPath = coverBlack.absolutePath)
            runSuspendingPumpingMainLooper {
                CoverAssetCache.ensureLoaded(bookBlack)
            }
            CoverAssetCache.drawDiagonalCoverWaterfallToCanvas(
                canvas = AndroidCanvas(canvasBmp2),
                w = 180f,
                h = 320f,
                bookIds = listOf(bookId),
                flowTimeSeconds = 0f,
                isLight = true,
                bgColor = lightPalette.background,
                skipFullClear = false,
                washSeedColor = lightPalette.primary,
                filterMode = LightWaterfallFilter.duotone,
                useAgslGradientMap = true,
                skipScrimOverlay = true,
            )

            var differingPixels = 0
            for (y in 0 until 160 step 4) {
                for (x in 0 until 180 step 4) {
                    if (canvasBmp1.getPixel(x, y) != canvasBmp2.getPixel(x, y)) {
                        differingPixels++
                    }
                }
            }
            assertTrue(
                "Replacing book cover must invalidate waterfall gradient tile cache and produce visibly different pixels, got diff=$differingPixels",
                differingPixels > 20,
            )
        } finally {
            canvasBmp1.recycle()
            canvasBmp2.recycle()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun staticLayoutPageCanvas_interactionsEnabledProviderBlocksMidCurlTapConsumptionAndRestoresAfterSettle() {
        val context = RuntimeEnvironment.getApplication()
        val style = ReadingStyle(fontSize = 20f)
        val bodyPaint = NativeStaticLayoutPager.createBodyPaint(context, style, density = 1f, textColorArgb = 0xFF000000.toInt())
        val titlePaint = NativeStaticLayoutPager.createTitlePaint(context, style, density = 1f, textColorArgb = 0xFF000000.toInt())
        val sampleText = "这是一段用于验证仿真翻页期间手势门控的正文标注段落，确保翻页中途绝不误吞点击或触发震动。"
        val pages = NativeStaticLayoutPager.paginateChapter(
            context = context,
            chapterIndex = 0,
            chapterTitle = "第一章",
            blocks = listOf(ReaderBlockItem(kind = "p", text = sampleText)),
            style = style,
            contentWidthPx = 310,
            contentHeightPx = 700,
            density = 1f,
            textColorArgb = 0xFF000000.toInt(),
        )
        assertTrue("Expected at least 1 paginated page", pages.isNotEmpty())
        val page = pages.first()
        val horizontalMarginPx = 40
        val topMarginPx = 60
        val annotation = ReaderAnnotation(
            id = "ann_1",
            bookId = "book_curl_gate",
            chapterIndex = 0,
            startCharOffset = page.startCharOffset,
            endCharOffset = page.endCharOffset.coerceAtLeast(page.startCharOffset + 4),
            quoteText = sampleText,
            style = AnnotationStyle.highlight,
            colorArgb = 0xFFFFD54F.toInt(),
            createdAtMillis = 1000L,
            updatedAtMillis = 1000L,
        )
        val resolvedRects = NativeStaticLayoutPager.resolveCharRangeRects(
            page = page,
            startOffset = annotation.startCharOffset,
            endOffset = annotation.endCharOffset,
            horizontalMarginPx = horizontalMarginPx.toFloat(),
            topMarginPx = topMarginPx.toFloat(),
            bodyPaint = bodyPaint,
            titlePaint = titlePaint,
        )
        assertTrue("Expected non-empty annotation rects", resolvedRects.isNotEmpty())
        val tapTarget = resolvedRects.first().center

        var interactionsEnabled by mutableStateOf(false)
        var annotationTaps = 0
        var parentTaps = 0

        composeRule.setContent {
            Box(
                modifier = Modifier
                    .size(390.dp, 844.dp)
                    .testTag("curlGateParent")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { parentTaps++ },
            ) {
                StaticLayoutPageCanvas(
                    page = page,
                    style = style,
                    bodyPaint = bodyPaint,
                    titlePaint = titlePaint,
                    mutedColor = Color.Gray,
                    horizontalMarginPx = horizontalMarginPx,
                    topMarginPx = topMarginPx,
                    contentWidthPx = 310,
                    loadImageBytes = { null },
                    onImageTapRootX = {},
                    onImageLongPress = { _, _ -> },
                    pageAnnotations = listOf(annotation),
                    onTapAnnotation = { _, _ -> annotationTaps++ },
                    interactionsEnabledProvider = { interactionsEnabled },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        composeRule.waitForIdle()

        // 1. While interactionsEnabled == false (mid-curl), tapping directly over the annotated text must NOT fire
        //    onTapAnnotation and must NOT consume the tap from the parent container.
        composeRule.onNodeWithTag("curlGateParent").performTouchInput {
            click(tapTarget)
        }
        composeRule.waitForIdle()
        assertEquals("Mid-curl tap must not trigger annotation tap", 0, annotationTaps)
        assertEquals("Mid-curl tap must pass through unconsumed to parent", 1, parentTaps)

        // 2. Once curl settles (interactionsEnabled == true), the exact same mounted PointerInputModifierNode
        //    must immediately handle and consume annotation taps cleanly.
        interactionsEnabled = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("curlGateParent").performTouchInput {
            click(tapTarget)
        }
        composeRule.waitForIdle()
        assertEquals("Post-settle tap must trigger annotation tap immediately", 1, annotationTaps)
        assertEquals("Post-settle annotation tap must be consumed and not leak to parent", 1, parentTaps)
    }

    @Test
    fun readerScreen_recapCard_preservesSnippetAndAnnotationsAcrossFadeOutAndSkipsStaleJumpProgress() {
        val fourDaysAgo = System.currentTimeMillis() - 4L * 24L * 60L * 60L * 1000L
        val sampleBook = BookEntry(
            id = "reader_recap_and_jump_test",
            title = "前情提要测试书",
            author = "测试作者",
            format = BookFormat.epub,
            bookDir = "",
            sourcePath = "",
            currentChapterIndex = 1,
            currentPage = 0,
            lastReadAtMillis = fourDaysAgo,
            importedAtMillis = fourDaysAgo,
            chapters = listOf(
                ReaderChapter(title = "第一章 序幕", href = "ch1.xhtml", filePath = ""),
                ReaderChapter(title = "第二章 归来", href = "ch2.xhtml", filePath = ""),
            ),
        )
        val recentAnnotation = ReaderAnnotation(
            id = "recap_ann_1",
            bookId = sampleBook.id,
            chapterIndex = 1,
            startCharOffset = 0,
            endCharOffset = 12,
            quoteText = "星光落在旧书页的边缘",
            style = AnnotationStyle.highlight,
            colorArgb = 0xFFFFD54F.toInt(),
            createdAtMillis = fourDaysAgo,
            updatedAtMillis = fourDaysAgo,
        )
        val palette = darkAppPalettes[AppThemeId.blue]!!
        val style = ReadingStyle(appTheme = AppThemeId.blue, readingFlow = ReadingFlowMode.slide, fontSize = 20f)
        val reportedChapters = mutableListOf<Int>()

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    ReaderScreen(
                        book = sampleBook,
                        style = style,
                        palette = palette,
                        loadChapterBlocks = { _, chIdx ->
                            listOf(
                                ReaderBlockItem(kind = "h1", text = if (chIdx == 0) "第一章 序幕" else "第二章 归来"),
                                ReaderBlockItem(kind = "p", text = "第二章正文内容，星光落在旧书页的边缘，微风轻轻吹过书桌。"),
                            )
                        },
                        loadImageBytes = { null },
                        onProgressChanged = { ch, _, _, _ -> reportedChapters += ch },
                        onUpdateStyle = {},
                        onToggleBookmark = {},
                        onRemoveBookmark = {},
                        onSaveImageToGallery = { _, _ -> },
                        onBack = {},
                        loadBookAnnotations = { listOf(recentAnnotation) },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        composeRule.waitUntil(5000L) { reportedChapters.isNotEmpty() }

        // 1. Opening directly on chapter 1 must NEVER report a bogus stale chapter 0 progress before jump settles
        assertTrue(
            "Opening directly on chapter 1 must report chapter 1 and never bogus chapter 0, got $reportedChapters",
            reportedChapters.isNotEmpty() && reportedChapters.all { it == 1 },
        )

        // 2. Recap card displays both header and recent annotation quote
        composeRule.onNodeWithText("星光落在旧书页的边缘").assertIsDisplayed()

        // 3. Dismiss recap card and verify annotation text stays mounted mid-fade (60ms into 260ms exit animation)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("关闭提示").performClick()
        composeRule.mainClock.advanceTimeBy(60L)
        assertTrue(
            "Recent annotation must stay intact during the 260ms exit fade-out rather than snap-vanishing on Frame 0",
            composeRule.onAllNodesWithText("星光落在旧书页的边缘").fetchSemanticsNodes().isNotEmpty(),
        )
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue(
            "Recap card should finish exiting after fade-out completes",
            composeRule.onAllNodesWithText("星光落在旧书页的边缘").fetchSemanticsNodes().isEmpty(),
        )
    }

    // ==================== Batch 40 (P0 Round 1) Regressions ====================

    @Test
    fun readerTypographyDragDraft_quantizesLayoutAndProvidesContinuousVisualScale() {
        val base = ReadingStyle(fontSize = 18f, fontWeightValue = 400, lineHeight = 1.65f, paragraphSpacing = 12f, pageMargin = 22f)
        val draftA = ReaderTypographyDragDraft(
            fontSize = 20.49f,
            fontWeightValue = 440,
            lineHeight = 1.63f,
            paragraphSpacing = 15.3f,
            letterSpacing = 0.23f,
            pageMargin = 23.2f,
        )
        val draftB = draftA.copy(fontSize = 20.51f)

        val quantizedA = draftA.toQuantizedLayoutStyle(base)
        val quantizedB = draftB.toQuantizedLayoutStyle(base)

        assertEquals(20f, quantizedA.fontSize, 0.001f)
        assertEquals(21f, quantizedB.fontSize, 0.001f)
        assertEquals(400, quantizedA.fontWeightValue)
        assertEquals(1.65f, quantizedA.lineHeight, 0.001f)
        assertEquals(15.3f, quantizedA.paragraphSpacing, 0.001f)
        assertEquals(0.25f, quantizedA.letterSpacing, 0.001f)
        assertEquals(24f, quantizedA.pageMargin, 0.001f)

        // Rendered size = quantizedFontSize * fontSizeVisualScale() must be C0-continuous across 20.49 -> 20.51
        val renderedA = quantizedA.fontSize * draftA.fontSizeVisualScale()
        val renderedB = quantizedB.fontSize * draftB.fontSizeVisualScale()
        assertEquals(20.49f, renderedA, 0.01f)
        assertEquals(20.51f, renderedB, 0.01f)
    }

    @Test
    fun repositionFixedPageParagraphSpacing_shiftsYOffsetsWithoutRebuildingSlices() {
        val page = ComposedPage(
            chapterIndex = 0,
            chapterTitle = "第一章",
            pageIndex = 0,
            totalPagesInChapter = 1,
            elements = listOf(
                PageElement.TextSlice(
                    text = "第一章 标题",
                    isTitle = true,
                    yOffset = 0f,
                    height = 60f,
                    startCharOffset = 0,
                    endCharOffset = 6,
                ),
                PageElement.TextSlice(
                    text = "正文第一段。",
                    isTitle = false,
                    yOffset = 96f,
                    height = 120f,
                    startCharOffset = 6,
                    endCharOffset = 12,
                ),
                PageElement.TextSlice(
                    text = "正文第二段。",
                    isTitle = false,
                    yOffset = 252f,
                    height = 100f,
                    startCharOffset = 12,
                    endCharOffset = 18,
                ),
            ),
            plainSnippet = "第一章 标题",
            startCharOffset = 0,
            endCharOffset = 18,
        )

        val shifted = NativeStaticLayoutPager.repositionFixedPageParagraphSpacing(
            page = page,
            paragraphSpacingDp = 20f,
            density = 3f,
            contentHeightPx = 1800,
        )
        assertEquals(3, shifted.elements.size)
        // Title at 0f; titleBottomSpacing = max(60 * 1.45, 36) = 87f -> second element at 60 + 87 = 147f
        assertEquals(0f, shifted.elements[0].yOffset, 0.01f)
        assertEquals(147f, shifted.elements[1].yOffset, 0.01f)
        // Third element at 147 + 120 + 60 = 327f
        assertEquals(327f, shifted.elements[2].yOffset, 0.01f)
    }

    @Test
    fun readerSettingsPanel_independentLayoutLabelAndDismissibleBannerKeepOverrideActive() {
        val palette = sampleLightPalettes().first()
        val paper = readerPalettes[ReaderBackgroundId.paper]!!
        val globalStyle = ReadingStyle(fontSize = 18f)
        var resetCalls = 0
        var promoteCalls = 0

        composeRule.setContent {
            val overrideState = remember {
                BookReadingOverride.fromGlobal(globalStyle).copy(fontSize = 22f)
            }
            val effectiveStyle = globalStyle.copy(fontSize = overrideState.fontSize)
            val glass = ReaderGlassColors.from(
                appPalette = palette,
                readerPaper = paper,
                overlayOpacity = effectiveStyle.readerOverlayOpacity,
            )
            CompositionLocalProvider(LocalReadingStyle provides effectiveStyle) {
                Box(modifier = Modifier.width(352.dp)) {
                    ReaderSettingsFloatingPanel(
                        bookTitle = "魔女之旅 第九卷",
                        globalStyle = globalStyle,
                        effectiveStyle = effectiveStyle,
                        bookOverride = overrideState,
                        palette = palette,
                        themeSwatchColor = paper.background,
                        glass = glass,
                        onResetBookOverride = { resetCalls++ },
                        onPromoteBookOverrideToGlobal = { promoteCalls++ },
                        onClosePanel = {},
                        onUpdateGlobalStyle = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Renamed label "独立版式" is shown instead of "本书独立"
        composeRule.onNodeWithText("独立版式").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("本书独立").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("恢复为通用版式").assertIsDisplayed()

        // Clicking banner × collapses banner without resetting or promoting override
        composeRule.onNodeWithContentDescription("收起提示").performClick()
        composeRule.waitForIdle()

        assertEquals(0, resetCalls)
        assertEquals(0, promoteCalls)
        assertTrue(
            "Grey scope banner should collapse after tapping ×",
            composeRule.onAllNodesWithText("恢复为通用版式").fetchSemanticsNodes().isEmpty(),
        )

        // Tapping "独立版式" re-expands the banner on demand
        composeRule.onNodeWithContentDescription("展开独立版式提示").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("恢复为通用版式").assertIsDisplayed()
    }
}
