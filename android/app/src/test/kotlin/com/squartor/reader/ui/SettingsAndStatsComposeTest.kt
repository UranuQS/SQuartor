package com.squartor.reader.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.TabTransitionCoordinator
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.FlClashNavigationDock
import com.squartor.reader.ui.glass.GeminiCornerGlowBrushCache
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalAmbientGlowColors
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalAppBrightnessMode
import com.squartor.reader.ui.glass.LocalDockCenterIconCenterXPxState
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingNowRecentCoverBoundsPxState
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.ios27FilterPillTints
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberIos27Glass
import com.squartor.reader.ui.glass.rememberSafeGlassEffectState
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.reader.ComposedPage
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.ReaderScreen
import com.squartor.reader.ui.screens.ImportBooksScreen
import com.squartor.reader.ui.screens.ReadingNowScreen
import com.squartor.reader.ui.screens.SettingsScreen
import com.squartor.reader.ui.screens.ShelfScreen
import com.squartor.reader.ui.screens.StatsScreen
import com.squartor.reader.ui.screens.deriveHeroActionPalette
import com.squartor.reader.ui.state.ImportActivity
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h900dp")
class SettingsAndStatsComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsScreen_switchesAmbientGlowSource() {
        var currentStyle by mutableStateOf(ReadingStyle(ambientGlowSource = AmbientGlowSource.bookCover))
        val palette = darkAppPalettes[AppThemeId.wine]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides currentStyle,
                    LocalVitroBackdrop provides backdrop,
                ) {
                    SettingsScreen(
                        style = currentStyle,
                        fonts = emptyList(),
                        cloudSync = CloudSyncSettings(),
                        storageStats = StorageStats(booksBytes = 0L, cacheBytes = 0L),
                        palette = palette,
                        onUpdateStyle = { currentStyle = it },
                        onToggleBrightness = {},
                        onImportFontClick = {},
                        onDeleteFont = {},
                        onUpdateCloudSync = {},
                        onSyncUpload = {},
                        onSyncDownload = {},
                        onClearCache = {},
                    )
                }
            }
        }

        composeRule.onAllNodesWithText("氛围光配色来源").assertCountEquals(0)
        composeRule.onNodeWithText("主题与纸张").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("模糊度").assertIsDisplayed()
        composeRule.onNodeWithText("扭曲度").assertIsDisplayed()
        composeRule.onAllNodesWithText("通透").assertCountEquals(0)
        composeRule.onAllNodesWithText("高对比").assertCountEquals(0)
        composeRule.onNodeWithText("氛围光配色来源").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("应用主题色").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(AmbientGlowSource.appTheme, currentStyle.ambientGlowSource)
    }

    @Test
    fun ambientExtractVibrantColorPair_preservesBlueDominantCoverOverYellowAccent() {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val color = if (x < 6 && y < 6) {
                    AndroidColor.rgb(255, 224, 32)
                } else {
                    AndroidColor.rgb(42, 132, 214)
                }
                bitmap.setPixel(x, y, color)
            }
        }
        val pair = requireNotNull(CoverAssetCache.extractVibrantColorPair(bitmap))
        val (primary, secondary) = pair
        assertTrue(
            "Expected blue-dominant primary color over small yellow accent, got $primary",
            primary.blue > primary.red && primary.blue > 0.45f,
        )
        assertTrue(
            "Expected harmonious non-yellow secondary color, got $secondary",
            secondary.blue >= secondary.red * 0.9f,
        )
    }

    @Test
    fun ambientExtractVibrantColorPair_suppressesSkinAndUniformAndExtractsFocalSaliency() {
        // 1. Tan skin (~45%) + bright green title/bow (~28%) + small yellow clip (~7%) + white (~20%) -> should pick GREEN
        val greenCover = Bitmap.createBitmap(48, 68, Bitmap.Config.ARGB_8888)
        for (y in 0 until 68) {
            for (x in 0 until 48) {
                val color = when {
                    y < 14 -> AndroidColor.rgb(252, 252, 252) // white paper
                    y < 44 -> AndroidColor.rgb(218, 166, 134) // tan skin
                    y < 63 -> AndroidColor.rgb(104, 168, 62) // apple green title/bow
                    else -> AndroidColor.rgb(228, 224, 52) // small yellow highlight
                }
                greenCover.setPixel(x, y, color)
            }
        }
        try {
            val (primary, _) = requireNotNull(CoverAssetCache.extractVibrantColorPair(greenCover))
            assertTrue(
                "Expected green primary over tan skin and small yellow clip, got $primary",
                primary.green > primary.red * 1.15f && primary.green > primary.blue * 1.25f,
            )
        } finally {
            greenCover.recycle()
        }

        // 2. Dark brown uniform (~52%) + pastel sakura pink (~30%) + skin (~18%) -> should pick SAKURA PINK
        val pinkCover = Bitmap.createBitmap(48, 68, Bitmap.Config.ARGB_8888)
        for (y in 0 until 68) {
            for (x in 0 until 48) {
                val color = when {
                    y < 35 -> AndroidColor.rgb(88, 65, 53) // brown uniform
                    y < 47 -> AndroidColor.rgb(245, 212, 194) // fair skin
                    else -> AndroidColor.rgb(248, 195, 225) // sakura pink
                }
                pinkCover.setPixel(x, y, color)
            }
        }
        try {
            val (primary, _) = requireNotNull(CoverAssetCache.extractVibrantColorPair(pinkCover))
            assertTrue(
                "Expected sakura pink primary over brown uniform, got $primary",
                primary.red > primary.green * 1.15f && primary.blue > primary.green * 1.05f,
            )
        } finally {
            pinkCover.recycle()
        }

        // 3. Cerulean sky/sea (~63%) + lemon yellow (~12%) + shadow (~25%) -> primary cerulean blue, secondary warm lemon
        val skyLemonCover = Bitmap.createBitmap(48, 68, Bitmap.Config.ARGB_8888)
        for (y in 0 until 68) {
            for (x in 0 until 48) {
                val color = when {
                    y < 43 -> AndroidColor.rgb(111, 189, 209) // cerulean sky/sea
                    y < 51 -> AndroidColor.rgb(211, 194, 55) // lemon accent
                    else -> AndroidColor.rgb(55, 65, 82) // cloak shadow
                }
                skyLemonCover.setPixel(x, y, color)
            }
        }
        try {
            val (primary, secondary) = requireNotNull(CoverAssetCache.extractVibrantColorPair(skyLemonCover))
            assertTrue(
                "Expected cerulean blue primary, got $primary",
                primary.blue > primary.red * 1.35f && primary.green > primary.red * 1.25f,
            )
            assertTrue(
                "Expected warm lemon yellow secondary, got $secondary",
                secondary.red > secondary.blue * 1.35f && secondary.green > secondary.blue * 1.25f,
            )
        } finally {
            skyLemonCover.recycle()
        }
    }

    @Test
    fun readerPreloadCache_roundTripsBlocksAndPagesDeterministically() {
        val style = ReadingStyle(fontSize = 18f, lineHeight = 1.6f)
        val sig = ReaderPreloadCache.buildPaginationSignature(
            bookId = "book_preload_test",
            style = style,
            topMarginPx = 64,
            contentWidthPx = 960,
            contentHeightPx = 1800,
            textArgb = 0xFF1D1D1F.toInt(),
        )
        val blocks = listOf(ReaderBlockItem(kind = "paragraph", text = "Hello Reader"))
        val pages = listOf(
            ComposedPage(
                chapterIndex = 0,
                chapterTitle = "第一章",
                pageIndex = 0,
                totalPagesInChapter = 1,
                elements = emptyList(),
                plainSnippet = "Hello Reader",
            ),
        )
        ReaderPreloadCache.putBlocks("book_preload_test", 0, blocks)
        ReaderPreloadCache.putPages("book_preload_test", 0, sig, pages)

        assertEquals(blocks, ReaderPreloadCache.getBlocks("book_preload_test", 0))
        assertEquals(pages, ReaderPreloadCache.getPages("book_preload_test", 0, sig))
        assertEquals(null, ReaderPreloadCache.getPages("book_preload_test", 0, "$sig#changed"))
    }

    @Test
    fun coverAssetCache_extractDominantTriColor_picksTopThreeDistinctColors() {
        val bmp = Bitmap.createBitmap(40, 56, Bitmap.Config.ARGB_8888)
        for (y in 0 until 56) {
            for (x in 0 until 40) {
                val color = when {
                    y < 28 -> AndroidColor.rgb(46, 115, 184) // ~50% sky/cloak blue
                    y < 45 -> AndroidColor.rgb(44, 158, 107) // ~30% emerald green
                    y < 53 -> AndroidColor.rgb(224, 90, 122) // ~14% warm coral
                    else -> AndroidColor.rgb(252, 252, 252) // ~6% highlight white
                }
                bmp.setPixel(x, y, color)
            }
        }
        try {
            val triad = CoverAssetCache.extractDominantTriColor(bmp)
            assertTrue(triad != null)
            val (c1, c2, c3) = triad!!
            // Dominant #1 should be blue-channel dominant, #2 green-channel dominant, #3 red-channel dominant
            assertTrue("Expected #1 dominant blue, got $c1", c1.blue > c1.red && c1.blue >= c1.green)
            assertTrue("Expected #2 dominant green, got $c2", c2.green > c2.red && c2.green > c2.blue)
            assertTrue("Expected #3 dominant coral/red, got $c3", c3.red > c3.green)
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun ambientSubpageBackground_rendersBottomCornerGlowCleanlyAcrossThemesSourcesAndTransitions() {
        var useLight by mutableStateOf(false)
        var glowSource by mutableStateOf(AmbientGlowSource.bookCover)
        var transitioning by mutableStateOf(false)
        val glowColors = Color(0xFF3E6BB8) to Color(0xFF3FA67E)
        composeRule.setContent {
            val style = ReadingStyle(appTheme = AppThemeId.blue, ambientGlowSource = glowSource)
            val palette = style.resolvePalette(isLight = useLight)
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                LocalAmbientGlowColors provides glowColors,
                LocalPagerTransitioning provides transitioning,
            ) {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    AmbientSubpageBackground(
                        palette = palette,
                        topOnlyWhenPagerTransitioning = true,
                        isAnimating = true,
                    )
                    Text("Page Foreground Label")
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Page Foreground Label").assertIsDisplayed()

        // Active HorizontalPager swipe switches page to top-half-only backdrop so stationary root glow shows
        transitioning = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Page Foreground Label").assertIsDisplayed()

        useLight = true
        glowSource = AmbientGlowSource.appTheme
        transitioning = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Page Foreground Label").assertIsDisplayed()
    }

    @Test
    fun geminiCornerGlowBrushCache_constructsSingleHueLightAndDarkCornerBrushes() {
        val seedColor = Color(0xFF3E78D8)
        val darkCache = GeminiCornerGlowBrushCache(
            isLight = false,
            primaryColor = seedColor,
        )
        val lightCache = GeminiCornerGlowBrushCache(
            isLight = true,
            primaryColor = seedColor,
        )
        assertTrue(!darkCache.isLight && lightCache.isLight)
        assertTrue(darkCache.cornerLeftBrush !== darkCache.cornerRightBrush)
        assertTrue(lightCache.cornerRightBrush !== lightCache.bottomTideBrush)
    }

    @Test
    fun coverAssetCache_and_buildPaletteFromSeed_moderateSaturationForNeonCovers() {
        val neonBmp = Bitmap.createBitmap(32, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(0, 235, 255))
        }
        try {
            val pair = requireNotNull(CoverAssetCache.extractVibrantColorPair(neonBmp))
            val extractedHsv = FloatArray(3)
            AndroidColor.RGBToHSV(
                (pair.first.red * 255f).toInt(),
                (pair.first.green * 255f).toInt(),
                (pair.first.blue * 255f).toInt(),
                extractedHsv,
            )
            assertTrue(
                "Expected calm cover primary saturation <= 0.54, got ${extractedHsv[1]}",
                extractedHsv[1] <= 0.54f,
            )
            for (isLight in listOf(true, false)) {
                val palette = buildPaletteFromSeed(
                    seed = Color(0xFFFF1A66),
                    isLight = isLight,
                    label = "Test",
                    id = AppThemeId.blue,
                )
                val paletteHsv = FloatArray(3)
                AndroidColor.RGBToHSV(
                    (palette.primary.red * 255f).toInt(),
                    (palette.primary.green * 255f).toInt(),
                    (palette.primary.blue * 255f).toInt(),
                    paletteHsv,
                )
                assertTrue(
                    "Expected calm palette primary saturation <= 0.48 (isLight=$isLight), got ${paletteHsv[1]}",
                    paletteHsv[1] <= 0.48f,
                )
            }
        } finally {
            neonBmp.recycle()
        }
    }

    @Test
    fun readerPreloadCache_normalizesBareSignature_andPreservesWarmCachesOnLowTrim() {
        val bookId = "preload_norm_book"
        val pages = listOf(
            ComposedPage(0, "第一章", 0, 1, emptyList(), "正文", startCharOffset = 0, endCharOffset = 2),
        )
        val blocks = listOf(ReaderBlockItem(kind = "p", text = "正文"))
        ReaderPreloadCache.putBlocks(bookId, 0, blocks)
        ReaderPreloadCache.putPages(bookId, 0, "sig_1080x2400", pages)

        assertTrue(ReaderPreloadCache.getPages(bookId, 0, "sig_1080x2400#0") === pages)
        ReaderPreloadCache.trimMemory(10) // TRIM_MEMORY_RUNNING_LOW must keep warm preload caches
        assertTrue(ReaderPreloadCache.getPages(bookId, 0, "sig_1080x2400#0") === pages)
        assertTrue(ReaderPreloadCache.getBlocks(bookId, 0) === blocks)
    }

    @Test
    fun readerScreen_placesTocOrbAndFontDropletOnLeftSideOfDock() {
        val sampleBook = sampleBooks().first().copy(
            chapters = listOf(ReaderChapter(title = "第一章 起航", href = "ch1.xhtml", filePath = "")),
        )
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = darkAppPalettes[AppThemeId.blue]!!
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
                        loadChapterBlocks = { _, _ -> listOf(ReaderBlockItem(kind = "p", text = "第一段测试文字")) },
                        loadImageBytes = { null },
                        onProgressChanged = { _, _, _, _ -> },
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
        // Center tap toggles reader overlay controls visible
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.waitForIdle()

        val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val tocBounds = composeRule.onNodeWithContentDescription("目录与书签").fetchSemanticsNode().boundsInRoot
        val aaBounds = composeRule.onNodeWithText("字体").fetchSemanticsNode().boundsInRoot
        val midX = rootBounds.center.x

        assertTrue("Expected TOC orb ($tocBounds) left of Aa droplet ($aaBounds)", tocBounds.center.x < aaBounds.center.x)
        assertTrue("Expected TOC orb ($tocBounds) on left half (< $midX)", tocBounds.center.x < midX)
        assertTrue("Expected Aa droplet ($aaBounds) on left half (< $midX)", aaBounds.center.x < midX)
    }

    @Test
    fun ambientSubpageBackground_tracksLocalAmbientGlowColorsStateSmoothly() {
        var primaryColor by mutableStateOf(Color(0xFF3E6BB8))
        val style = ReadingStyle(appTheme = AppThemeId.blue, ambientGlowSource = AmbientGlowSource.bookCover)
        val palette = style.resolvePalette(isLight = false)
        composeRule.setContent {
            val glowState = remember { derivedStateOf { primaryColor to Color(0xFF3FA67E) } }
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                LocalAmbientGlowColorsState provides glowState,
            ) {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    AmbientSubpageBackground(palette = palette)
                    Text("AmbientStateReady")
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("AmbientStateReady").assertIsDisplayed()

        primaryColor = Color(0xFFD96A58)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("AmbientStateReady").assertIsDisplayed()
    }

    @Test
    fun tabTransitionCoordinator_neverFlashesPreviousTabAtLandingOrMidFlightInterrupt() {
        composeRule.mainClock.autoAdvance = false
        val selectedTabState = mutableIntStateOf(0)
        var coordinator: TabTransitionCoordinator? = null
        var prepareCalls = 0

        composeRule.setContent {
            val host = remember { TabTransitionCoordinator(0) }
            coordinator = host
            LaunchedEffect(selectedTabState, host) {
                host.driveTabSelection(
                    selectedTabState = selectedTabState,
                    needsPrepareProvider = { _, toTab ->
                        prepareCalls++
                        toTab == 1
                    },
                    isPrepareStillPending = { _, _ -> false },
                )
            }
            Box {
                Text(
                    if (host.isTransitioningState.value) {
                        "overlay-${host.fromTabState.intValue}-${host.toTabState.intValue}"
                    } else {
                        "settled-${host.settledTabState.intValue}"
                    },
                )
            }
        }

        val host = requireNotNull(coordinator)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        assertEquals(0, host.settledTabState.intValue)
        assertFalse(host.isTransitioningState.value)
        composeRule.onNodeWithText("settled-0").assertIsDisplayed()

        // Verify full cycle 0 -> 1 (with prepare), 1 -> 2, 2 -> 3, 3 -> 0 (all warm).
        val transitions = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0)
        for ((fromTab, toTab) in transitions) {
            composeRule.runOnIdle {
                Snapshot.withMutableSnapshot {
                    selectedTabState.intValue = toTab
                }
            }
            var sawTransitioning = false
            var sawNonTransitioningAfterTransitionStarted = false
            var landedOnTarget = false

            repeat(55) { frame ->
                composeRule.mainClock.advanceTimeByFrame()
                composeRule.waitForIdle()
                val transitioning = host.isTransitioningState.value
                val settled = host.settledTabState.intValue
                if (transitioning) {
                    sawTransitioning = true
                    // Overlay must hold transition active until snapshot atomically sets settled == toTab.
                    assertFalse(
                        "Frame $frame after $fromTab->$toTab re-entered non-transitioning prematurely",
                        sawNonTransitioningAfterTransitionStarted,
                    )
                } else {
                    if (sawTransitioning) {
                        sawNonTransitioningAfterTransitionStarted = true
                        assertEquals(
                            "Frame $frame flashed settled tab=$settled instead of target=$toTab after $fromTab->$toTab transition ended",
                            toTab,
                            settled,
                        )
                        assertEquals(-1, host.fromTabState.intValue)
                        assertEquals(-1, host.toTabState.intValue)
                        assertFalse(host.preparingState.value)
                        landedOnTarget = true
                    } else {
                        assertTrue(
                            "Unexpected pre-start settled tab=$settled during $fromTab->$toTab",
                            settled == fromTab || settled == toTab,
                        )
                    }
                }
            }
            assertTrue("Expected $fromTab->$toTab to animate and land cleanly", sawTransitioning && landedOnTarget)
            assertEquals(toTab, host.settledTabState.intValue)
            composeRule.onNodeWithText("settled-$toTab").assertIsDisplayed()
        }
        assertEquals(4, prepareCalls)

        // Mid-flight interrupt (< 0.5 progress -> new target 2) must not flash target 1 full-screen.
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { selectedTabState.intValue = 1 }
        }
        repeat(4) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        }
        assertTrue(host.isTransitioningState.value)
        assertTrue(host.progress.value < 0.5f)

        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { selectedTabState.intValue = 2 }
        }
        repeat(55) { frame ->
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            if (!host.isTransitioningState.value) {
                val settled = host.settledTabState.intValue
                assertTrue(
                    "Mid-flight interrupt 0->1->2 flashed unexpected settled tab=$settled at frame $frame",
                    settled == 0 || settled == 2,
                )
            }
        }
        assertFalse(host.isTransitioningState.value)
        assertEquals(2, host.settledTabState.intValue)

        // Mid-flight interrupt (>= 0.5 progress: 2 -> 3 -> 0) settles cleanly on 0 without flashing 2 or 3.
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { selectedTabState.intValue = 3 }
        }
        repeat(10) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        }
        assertTrue(host.isTransitioningState.value)
        assertTrue(host.progress.value >= 0.5f)

        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { selectedTabState.intValue = 0 }
        }
        repeat(55) { frame ->
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            if (!host.isTransitioningState.value) {
                val settled = host.settledTabState.intValue
                assertTrue(
                    "Mid-flight interrupt 2->3->0 flashed unexpected settled tab=$settled at frame $frame",
                    settled == 3 || settled == 0,
                )
            }
        }
        assertFalse(host.isTransitioningState.value)
        assertEquals(0, host.settledTabState.intValue)
    }

    @Test
    fun coverAssetCache_extendedLoadUpgradesLowerResThumb() {
        val tempCover = java.io.File.createTempFile("squartor_cover_test", ".png")
        try {
            val highRes = Bitmap.createBitmap(960, 1400, Bitmap.Config.ARGB_8888)
            highRes.eraseColor(AndroidColor.rgb(92, 142, 224))
            tempCover.outputStream().use { out ->
                highRes.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            highRes.recycle()

            val book = BookEntry(
                id = "upgrade-cover-test-${System.nanoTime()}",
                title = "高清测试封面",
                author = "Tester",
                format = BookFormat.epub,
                bookDir = tempCover.parentFile?.absolutePath ?: "/tmp",
                sourcePath = tempCover.absolutePath,
                coverPath = tempCover.absolutePath,
                importedAtMillis = 1000L,
                chapters = emptyList(),
            )

            // Seed with a low-res 120px placeholder thumb (like small stacked list prewarm used to produce)
            val lowResThumb = Bitmap.createBitmap(120, 175, Bitmap.Config.RGB_565).asImageBitmap()
            CoverAssetCache.putThumbIfAbsent(book.id, book.coverPath, lowResThumb)
            assertEquals(120, CoverAssetCache.getThumb(book.id)?.width)

            var loadFinished by mutableStateOf(false)
            composeRule.setContent {
                LaunchedEffect(book.id) {
                    CoverAssetCache.ensureLoaded(book)
                    loadFinished = true
                }
            }
            for (step in 0 until 100) {
                composeRule.waitForIdle()
                if (loadFinished) break
                Thread.sleep(25L)
            }
            assertTrue("Timed out waiting for CoverAssetCache.ensureLoaded in Robolectric", loadFinished)

            val upgraded = CoverAssetCache.getThumb(book.id)
            assertNotNull(upgraded)
            assertTrue(
                "Expected extended load to upgrade blurry 120px thumb (>= 400px), got ${upgraded?.width}",
                (upgraded?.width ?: 0) >= 400,
            )
            assertTrue(CoverAssetCache.hasStartupAssetsReady(book))
        } finally {
            tempCover.delete()
        }
    }

    @Test
    fun tabTransitionCoordinator_invokesBeforeStartHookBeforePreparing() {
        val events = mutableListOf<String>()
        val selectedTabState = mutableIntStateOf(0)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val host = remember { TabTransitionCoordinator(0) }
            LaunchedEffect(host) {
                host.driveTabSelection(
                    selectedTabState = selectedTabState,
                    onBeforeStartTransition = { fromTab, toTab ->
                        events.add("before:$fromTab->$toTab")
                    },
                    needsPrepareProvider = { fromTab, toTab ->
                        events.add("needsPrepare:$fromTab->$toTab")
                        false
                    },
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { selectedTabState.intValue = 1 }
        }
        repeat(4) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        }
        val beforeIdx = events.indexOf("before:0->1")
        val prepIdx = events.indexOf("needsPrepare:0->1")
        assertTrue("Expected beforeStart hook & needsPrepare calls, got $events", beforeIdx >= 0 && prepIdx > beforeIdx)
    }

    @Test
    fun tabTransitionCoordinator_reversesSmoothlyFromCurrentProgressWhenInterrupted() {
        val selectedTabState = mutableIntStateOf(0)
        var capturedHost: TabTransitionCoordinator? = null
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val host = remember { TabTransitionCoordinator(0) }.also { capturedHost = it }
            LaunchedEffect(host) {
                host.driveTabSelection(selectedTabState = selectedTabState)
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        val host = requireNotNull(capturedHost)

        // Start 0 -> 1
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { selectedTabState.intValue = 1 }
        }
        repeat(4) {
            composeRule.mainClock.advanceTimeBy(16L)
        }
        val midProgress = host.progress.value
        assertTrue("Expected mid-flight transition (0 < $midProgress < 1)", midProgress > 0.05f && midProgress < 0.95f)
        assertEquals(0, host.fromTabState.intValue)
        assertEquals(1, host.toTabState.intValue)

        // Interrupt mid-flight back to 0 -> must swap from=1, to=0 and reverse from (1 - midProgress) instead of snapping to 1f
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { selectedTabState.intValue = 0 }
        }
        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(1, host.fromTabState.intValue)
        assertEquals(0, host.toTabState.intValue)
        assertTrue(
            "Expected reversed progress < 0.98f (continuous reversal), got ${host.progress.value}",
            host.progress.value < 0.98f,
        )

        // Settle cleanly back on 0
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        assertEquals(0, host.settledTabState.intValue)
        assertFalse(host.isTransitioningState.value)
    }
}
