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
class ReadingNowComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun readingNowScreen_emptyStateComposesCleanly() {
        var openShelfClicks = 0
        val palette = darkAppPalettes[AppThemeId.blue]!!
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                ReadingNowScreen(
                    books = emptyList(),
                    todaySeconds = 0,
                    weekSeconds = 0,
                    monthSeconds = 0,
                    weekDailySeconds = List(7) { 0 },
                    palette = palette,
                    onOpenBook = {},
                    onOpenShelf = { openShelfClicks++ },
                    onOpenStats = {},
                    onToggleBrightness = {},
                )
            }
        }

        composeRule.onNodeWithText(
            "前往「书架」导入 TXT 或 EPUB 书籍，正在阅读的书会置顶呈现在这里。",
            substring = true,
        ).assertIsDisplayed()
        assertEquals(0, openShelfClicks)
    }

    @Test
    fun readingNowScreen_populatedCardsComposeInLightAndDarkWithoutErrors() {
        var isLightMode by mutableStateOf(true)
        val books = sampleBooks()
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = if (isLightMode) {
                ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            } else {
                darkAppPalettes[AppThemeId.wine]!!
            }
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 4560,
                        weekSeconds = 4560,
                        monthSeconds = 4560,
                        weekDailySeconds = listOf(0, 1200, 0, 2400, 4560, 0, 0),
                        bookStats = mapOf(books.first().id to mapOf("2026-11-16" to 1200)),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("本周累计阅读").assertIsDisplayed()
        composeRule.onNodeWithText("本月累计").assertIsDisplayed()
        composeRule.onNodeWithText("已读完").assertIsDisplayed()
        composeRule.onNodeWithText("书架藏书").assertIsDisplayed()
        composeRule.onNodeWithText("最近阅读").assertIsDisplayed()
        composeRule.onNodeWithText("继续阅读 · 25%").assertIsDisplayed()
        composeRule.onNodeWithText("第一章").assertIsDisplayed()
        composeRule.onNodeWithText("已阅读 20 分钟").assertIsDisplayed()
        composeRule.onAllNodesWithText("全部书架").assertCountEquals(0)

        isLightMode = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("本周累计阅读").assertIsDisplayed()
        composeRule.onNodeWithText("继续阅读 · 25%").assertIsDisplayed()
        composeRule.onNodeWithText("第一章").assertIsDisplayed()
        composeRule.onAllNodesWithText("全部书架").assertCountEquals(0)
    }

    @Test
    fun deriveHeroActionPalette_balancesSolidDeeperCapsuleAndLighterOuterRingWithContrast() {
        val sampleInputs = listOf(
            Color(0xFF547FA4), // slate blue
            Color(0xFFD9BE60), // citrus yellow (Witch 24)
            Color(0xFF85D6A5), // celadon mint (Maomao)
            Color(0xFFD28EA8), // sakura rose (Witch 9)
            Color(0xFF7B2145), // deep wine
            Color(0xFF8FB8E8), // pale sky blue
            Color(0xFF8A8E99), // neutral slate
        )
        for (raw in sampleInputs) {
            for (isLight in listOf(true, false)) {
                val heroPalette = deriveHeroActionPalette(
                    rawColor = raw,
                    fallbackPrimary = Color(0xFFB64566),
                    isLight = isLight,
                )
                assertEquals(
                    "Expected unified white CTA text under Plan 1 for $raw (isLight=$isLight)",
                    Color.White,
                    heroPalette.ctaContent,
                )
                val capLum = heroPalette.ctaContainer.luminance()
                val ringLum = heroPalette.ringProgress.luminance()
                val minExpectedContrast = if (isLight) 4.0f else 4.4f
                val whiteContrast = (maxOf(Color.White.luminance(), capLum) + 0.05f) /
                    (minOf(Color.White.luminance(), capLum) + 0.05f)
                assertTrue(
                    "Expected white text contrast >= $minExpectedContrast for $raw (isLight=$isLight), got $whiteContrast",
                    whiteContrast >= minExpectedContrast,
                )
                assertTrue(
                    "Expected outer ring lighter than inner solid capsule for $raw (isLight=$isLight), got ring=$ringLum vs cap=$capLum",
                    ringLum > capLum,
                )
                if (isLight) {
                    val cardLum = Color(0xFFF5F6F8).luminance()
                    val ringCardContrast = (maxOf(cardLum, ringLum) + 0.05f) /
                        (minOf(cardLum, ringLum) + 0.05f)
                    assertTrue(
                        "Expected visible light-mode progress ring (contrast >= 1.80 vs card) for $raw, got $ringCardContrast",
                        ringCardContrast >= 1.80f,
                    )
                    assertTrue(
                        "Expected soft light mist unreached track (lum 0.50..0.85, alpha >= 0.9) for $raw, got ${heroPalette.ringUnreached}",
                        heroPalette.ringUnreached.luminance() in 0.50f..0.85f &&
                            heroPalette.ringUnreached.alpha >= 0.9f,
                    )
                } else {
                    assertTrue(
                        "Expected translucent dark frosted unreached track (lum 0.02..0.15, alpha in 0.45..0.70) for $raw, got ${heroPalette.ringUnreached}",
                        heroPalette.ringUnreached.luminance() in 0.02f..0.15f &&
                            heroPalette.ringUnreached.alpha in 0.45f..0.70f,
                    )
                }
            }
        }
    }

    @Test
    fun readingNowScreen_transitionsChapterAndHeroBookSmoothly() {
        var booksState by mutableStateOf(sampleBooks())
        val palette = darkAppPalettes[AppThemeId.blue]!!
        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                ReadingNowScreen(
                    books = booksState,
                    todaySeconds = 600,
                    weekSeconds = 1200,
                    monthSeconds = 3600,
                    weekDailySeconds = listOf(100, 200, 150, 0, 150, 300, 300),
                    palette = palette,
                    onOpenBook = {},
                    onOpenShelf = {},
                    onOpenStats = {},
                    onToggleBrightness = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("继续阅读 · 25%").assertIsDisplayed()
        composeRule.onNodeWithText("第一章").assertIsDisplayed()

        // Same Hero book progresses from Chapter 1 -> Chapter 2
        val updatedA = booksState[0].copy(
            currentChapterIndex = 1,
            progress = 0.55,
            chapters = listOf(
                ReaderChapter(title = "第一章", href = "ch1.xhtml", filePath = "ch1.xhtml"),
                ReaderChapter(title = "第二章", href = "ch2.xhtml", filePath = "ch2.xhtml"),
            ),
        )
        booksState = listOf(updatedA, booksState[1])
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("继续阅读 · 55%").assertIsDisplayed()
        composeRule.onNodeWithText("第二章").assertIsDisplayed()

        // Switching Hero book cleanly crossfades Hero from b1 -> b2
        booksState = listOf(
            booksState[1].copy(lastReadAtMillis = 1_800_000_000_000L),
            updatedA,
        )
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("魔女之旅 02").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("继续阅读 · 9%").assertIsDisplayed()
        composeRule.onNodeWithText("序章").assertIsDisplayed()
        // Recent vertical shelf card displays title only ("魔女之旅 01"), omitting chapter/progress clutter
        composeRule.onAllNodesWithText("魔女之旅 01").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("第二章").assertCountEquals(0)
    }

    @Test
    fun readingNowScreen_offscreenFreezesAmbientGlowStateReadsAndResumesOnReveal() {
        val backingGlow = mutableStateOf(Color(0xFF3366CC) to Color(0xFF112244))
        var countingEnabled = false
        var readsWhileCounting = 0
        val trackedGlowState = object : State<Pair<Color, Color>> {
            override val value: Pair<Color, Color>
                get() {
                    if (countingEnabled) {
                        readsWhileCounting++
                    }
                    return backingGlow.value
                }
        }
        var isActive by mutableStateOf(true)
        var isVisible by mutableStateOf(true)
        val books = sampleBooks()
        val palette = darkAppPalettes[AppThemeId.blue]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
                LocalAmbientGlowColorsState provides trackedGlowState,
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 1200,
                        weekSeconds = 2400,
                        monthSeconds = 3600,
                        weekDailySeconds = listOf(200, 300, 100, 400, 0, 200, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                        isActive = isActive,
                        isVisible = isVisible,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        isActive = false
        isVisible = false
        composeRule.waitForIdle()

        readsWhileCounting = 0
        countingEnabled = true
        backingGlow.value = Color(0xFFAA3355) to Color(0xFF441122)
        backingGlow.value = Color(0xFF228855) to Color(0xFF114422)
        composeRule.waitForIdle()
        assertEquals(
            "Offscreen ReadingNowScreen must not subscribe to live ambient glow updates",
            0,
            readsWhileCounting,
        )

        isActive = true
        isVisible = true
        composeRule.waitForIdle()
        assertTrue(
            "Visible ReadingNowScreen must resume observing live ambient glow updates",
            readsWhileCounting > 0,
        )
    }

    @Test
    fun readingNowRecentSection_rendersVerticalTitleOnlyCardsAndFlipsPages() {
        val sample = sampleBooks().first()
        val books = (0 until 5).map { idx ->
            sample.copy(
                id = "recent_book_$idx",
                title = "测试书名_$idx",
                lastReadAtMillis = 10_000L - idx * 100L,
                progress = if (idx == 0) 0.15 else 0.42,
            )
        }
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 1200,
                        weekSeconds = 3600,
                        monthSeconds = 7200,
                        weekDailySeconds = listOf(0, 1200, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Gallery books are books 1..4 (book 0 is Hero); Page 1 shows books 1..3 (3 per vertical page), title only, no "1 / 2" clutter
        composeRule.onNodeWithText("测试书名_1").assertIsDisplayed()
        composeRule.onNodeWithText("测试书名_2").assertIsDisplayed()
        composeRule.onNodeWithText("测试书名_3").assertIsDisplayed()
        composeRule.onAllNodesWithText("1 / 2").assertCountEquals(0)
        // Recent cards no longer render percentage badges ("42%")
        composeRule.onAllNodesWithText("42%").assertCountEquals(0)

        // Tap upward theme-colored cue to flip cleanly to Page 2 showing book 4
        composeRule.onNodeWithContentDescription("上翻查看更多最近阅读").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("测试书名_4").assertIsDisplayed()
        composeRule.onAllNodesWithText("2 / 2").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("返回首页最近阅读").assertIsDisplayed()
    }

    @Test
    fun readingNowRecentSection_prioritizesReadBooksAndDeduplicatesIdenticalUnreadEntries() {
        val sample = sampleBooks().first()
        val books = listOf(
            // Hero book (most recent)
            sample.copy(id = "hero", title = "主卡片书", lastReadAtMillis = 50_000L, progress = 0.2),
            // Actually read book imported earlier -> must outrank newer unread imports
            sample.copy(id = "read_old", title = "已读书籍", lastReadAtMillis = 20_000L, progress = 0.9),
            // Two unread identical-title volumes imported very recently -> deduplicate to 1
            sample.copy(id = "unread_dup1", title = "无职转生 完全收录版", lastReadAtMillis = null, importedAtMillis = 90_000L, progress = 0.0),
            sample.copy(id = "unread_dup2", title = "无职转生 完全收录版", lastReadAtMillis = null, importedAtMillis = 91_000L, progress = 0.0),
            sample.copy(id = "unread_other", title = "不同Unread书", lastReadAtMillis = null, importedAtMillis = 89_000L, progress = 0.0),
        )
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 600,
                        weekSeconds = 600,
                        monthSeconds = 600,
                        weekDailySeconds = listOf(0, 0, 600, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("已读书籍").assertIsDisplayed()
        composeRule.onAllNodesWithText("无职转生 完全收录版").assertCountEquals(1)
        composeRule.onNodeWithText("不同Unread书").assertIsDisplayed()
    }

    @Test
    fun readingNowRecentSection_followsVerticalDragAndPreviewsAdjacentGroupBeforeRelease() {
        val sample = sampleBooks().first()
        val books = (0 until 5).map { idx ->
            sample.copy(
                id = "follow_book_$idx",
                title = "跟手测试书_$idx",
                lastReadAtMillis = 20_000L - idx * 100L,
                progress = if (idx == 0) 0.15 else 0.42,
            )
        }
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 1200,
                        weekSeconds = 3600,
                        monthSeconds = 7200,
                        weekDailySeconds = listOf(0, 1200, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Resting state: liquid glass header capsule is displayed; Page 1 shows books 1..3; Page 2 is hidden offscreen
        composeRule.onNodeWithText("最近阅读").assertIsDisplayed()
        composeRule.onNodeWithText("跟手测试书_1").assertIsDisplayed()
        composeRule.onAllNodesWithText("跟手测试书_4").assertCountEquals(0)

        val initialBook1Top = composeRule.onNodeWithText("跟手测试书_1").getUnclippedBoundsInRoot().top
        composeRule.mainClock.autoAdvance = false

        // Drag upward WITHOUT releasing: Page 1 follows finger UP and Page 2 ("跟手测试书_4") glides UP into preview
        composeRule.onNodeWithText("跟手测试书_2").performTouchInput {
            down(center)
            moveBy(Offset(0f, -15f))
            moveBy(Offset(0f, -65f))
        }
        composeRule.mainClock.advanceTimeByFrame()

        val dragMidBook1Top = composeRule.onNodeWithText("跟手测试书_1").getUnclippedBoundsInRoot().top
        assertTrue(
            "Expected active card to move up during drag: $dragMidBook1Top < $initialBook1Top",
            dragMidBook1Top < initialBook1Top,
        )
        composeRule.onAllNodesWithText("跟手测试书_4").assertCountEquals(1)
        val previewStep1Top = composeRule.onNodeWithText("跟手测试书_4").getUnclippedBoundsInRoot().top

        // Drag further up still holding finger: both groups follow further upward
        composeRule.onNodeWithText("跟手测试书_2").performTouchInput {
            moveBy(Offset(0f, -80f))
        }
        composeRule.mainClock.advanceTimeByFrame()
        val previewStep2Top = composeRule.onNodeWithText("跟手测试书_4").getUnclippedBoundsInRoot().top
        assertTrue(
            "Expected preview group to track higher as finger continues dragging up: $previewStep2Top < $previewStep1Top",
            previewStep2Top < previewStep1Top,
        )
        assertTrue("Expected preview book to enter screen viewport ($previewStep2Top < 900.dp)", previewStep2Top < 900.dp)

        // Release -> completes smooth flip to Page 2 cleanly
        composeRule.onNodeWithText("跟手测试书_2").performTouchInput {
            up()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("跟手测试书_4").assertIsDisplayed()
        composeRule.onAllNodesWithText("跟手测试书_1").assertCountEquals(0)

        // Now from Page 2, drag downward WITHOUT releasing -> Page 1 descends back as live preview!
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("跟手测试书_4").performTouchInput {
            down(center)
            moveBy(Offset(0f, 15f))
            moveBy(Offset(0f, 95f))
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithText("跟手测试书_1").assertCountEquals(1)
        val backPreviewTop = composeRule.onNodeWithText("跟手测试书_1").getUnclippedBoundsInRoot().top
        assertTrue(
            "Expected Page 1 preview to stay above Page 2 during downward drag ($backPreviewTop < 900.dp)",
            backPreviewTop < composeRule.onNodeWithText("跟手测试书_4").getUnclippedBoundsInRoot().top,
        )

        composeRule.onNodeWithText("跟手测试书_4").performTouchInput {
            up()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("跟手测试书_1").assertIsDisplayed()
    }

    @Test
    fun readingNowRecentSection_moderateDragImmediatelyRevealsPreviewAboveDock() {
        val sample = sampleBooks().first()
        val books = (0 until 5).map { idx ->
            sample.copy(
                id = "mod_drag_book_$idx",
                title = "跟手预览书_$idx",
                lastReadAtMillis = 40_000L - idx * 100L,
                progress = if (idx == 0) 0.2 else 0.55,
            )
        }
        var dragSpanPx = 0f
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            val density = LocalDensity.current
            dragSpanPx = with(density) { 56.dp.toPx() }
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 1200,
                        weekSeconds = 3600,
                        monthSeconds = 7200,
                        weekDailySeconds = listOf(0, 1200, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val pillTopBeforeDrag = composeRule.onNodeWithText("最近阅读").getUnclippedBoundsInRoot().top
        composeRule.mainClock.autoAdvance = false

        // Moderate 56dp upward drag while holding finger -> Page 2 must already emerge clearly ABOVE Dock
        composeRule.onNodeWithText("跟手预览书_2").performTouchInput {
            down(center)
            moveBy(Offset(0f, -10f))
            moveBy(Offset(0f, -dragSpanPx))
        }
        composeRule.mainClock.advanceTimeByFrame()

        val pillTopDuringDrag = composeRule.onNodeWithText("最近阅读").getUnclippedBoundsInRoot().top
        assertEquals(
            "Floating 最近阅读 liquid glass capsule must stay anchored while cards slide beneath it",
            pillTopBeforeDrag.value,
            pillTopDuringDrag.value,
            0.5f,
        )
        composeRule.onAllNodesWithText("跟手预览书_4").assertCountEquals(1)
        val previewMidTop = composeRule.onNodeWithText("跟手预览书_4").getUnclippedBoundsInRoot().top
        assertTrue(
            "Expected Page 2 preview to appear visibly above the Dock even on moderate 56dp drag ($previewMidTop < 780.dp)",
            previewMidTop < 780.dp,
        )

        // Release and verify smooth flip to Page 2
        composeRule.onNodeWithText("跟手预览书_2").performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("跟手预览书_4").assertIsDisplayed()

        // Moderate 64dp downward drag from Page 2 -> Page 1 immediately peeks down below upper lip
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("跟手预览书_4").performTouchInput {
            down(center)
            moveBy(Offset(0f, 10f))
            moveBy(Offset(0f, dragSpanPx * 1.15f))
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onAllNodesWithText("跟手预览书_1").assertCountEquals(1)
        val backTop = composeRule.onNodeWithText("跟手预览书_1").getUnclippedBoundsInRoot().top
        val page2Top = composeRule.onNodeWithText("跟手预览书_4").getUnclippedBoundsInRoot().top
        assertTrue("Expected Page 1 preview above Page 2 during downward drag ($backTop < $page2Top)", backTop < page2Top)
        composeRule.onNodeWithText("跟手预览书_4").performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    @Test
    fun readingNowScreen_chevronClickFlipsAndUpdatesAccessibilityState() {
        val sample = sampleBooks().first()
        val books = (0 until 5).map { idx ->
            sample.copy(
                id = "chev_book_$idx",
                title = "翻页提示书_$idx",
                lastReadAtMillis = 50_000L - idx * 100L,
                progress = if (idx == 0) 0.1 else 0.4,
            )
        }
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 900,
                        weekSeconds = 2400,
                        monthSeconds = 4800,
                        weekDailySeconds = listOf(0, 900, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("翻页提示书_1").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("上翻查看更多最近阅读").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("翻页提示书_4").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回首页最近阅读").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("翻页提示书_1").assertIsDisplayed()
    }

    @Test
    fun recentCapsule_floatingLiquidGlassChromeRendersAcrossLightAndDarkAndSettlesIdle() {
        val sample = sampleBooks().first()
        val books = (0 until 5).map { idx ->
            sample.copy(
                id = "capsule_book_$idx",
                title = "胶囊书籍_$idx",
                lastReadAtMillis = 90_000L - idx * 100L,
                progress = if (idx == 0) 0.25 else 0.5,
            )
        }
        var isLight by mutableStateOf(true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = isLight)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 420,
                        weekSeconds = 1800,
                        monthSeconds = 3600,
                        weekDailySeconds = listOf(0, 420, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = { isLight = !isLight },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val lightBounds = composeRule.onNodeWithText("最近阅读").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Expected 最近阅读 pill positioned below Hero stage", lightBounds.top.value > 250f)

        isLight = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("最近阅读").assertIsDisplayed()
    }

    @Test
    fun readingNowTopBar_localAppBrightnessModeOverride_updatesIconWithoutMutatingReadingStyle() {
        val sample = sampleBooks().first()
        var brightnessMode by mutableStateOf(AppBrightnessMode.dark)
        val invariantGlassStyle = ReadingStyle(
            appTheme = AppThemeId.wine,
            brightnessMode = AppBrightnessMode.system,
        )
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = false)
            CompositionLocalProvider(
                LocalReadingStyle provides invariantGlassStyle,
                LocalAppBrightnessMode provides brightnessMode,
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = listOf(sample),
                        todaySeconds = 180,
                        weekSeconds = 900,
                        monthSeconds = 2400,
                        weekDailySeconds = listOf(0, 180, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("深浅色：深色").assertIsDisplayed()

        brightnessMode = AppBrightnessMode.system
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("深浅色：跟随设备").assertIsDisplayed()

        brightnessMode = AppBrightnessMode.light
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("深浅色：浅色").assertIsDisplayed()
    }

    @Test
    fun readingNow_bareRecentCoversFlushAndDockCenterIconAnchorReported() {
        val books = sampleBooks()
        var reportedCenterX by mutableFloatStateOf(-1f)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            val anchorState = remember { mutableFloatStateOf(-1f) }
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
                LocalDockCenterIconCenterXPxState provides anchorState,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 420,
                        weekSeconds = 1800,
                        monthSeconds = 3600,
                        weekDailySeconds = listOf(0, 420, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                    FlClashNavigationDock(
                        selectedIndex = 0,
                        palette = palette,
                        hidden = false,
                        onSelected = {},
                        contextualAction = DockContextualAction(
                            icon = Icons.Rounded.Add,
                            contentDescription = "添加书籍",
                            onClick = {},
                        ),
                        backdrop = backdrop,
                        onCenterDestinationCenterXChanged = { cx ->
                            reportedCenterX = cx
                            anchorState.floatValue = cx
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val firstRecentBook = books.drop(1).first()
        val coverBounds = composeRule.onNode(hasClickAction() and hasText(firstRecentBook.title)).getUnclippedBoundsInRoot()
        assertTrue(
            "Expected bare recent book cover left edge at 20.dp (was ${coverBounds.left.value})",
            kotlin.math.abs(coverBounds.left.value - 20f) <= 1.5f,
        )
        val statsIconBounds = composeRule.onAllNodesWithContentDescription("统计").onFirst().getUnclippedBoundsInRoot()
        val densityPx = composeRule.density.density
        val statsCenterPx = ((statsIconBounds.left + statsIconBounds.right).value * 0.5f) * densityPx
        assertTrue(
            "Expected Dock center tab (统计) center anchor $reportedCenterX px to match stats icon center $statsCenterPx px",
            reportedCenterX > 0f && kotlin.math.abs(reportedCenterX - statsCenterPx) <= 1.5f * densityPx,
        )
    }

    @Test
    fun recentPager_clickAndVerticalDragMidFlip_interruptsAndReversesSmoothly() {
        val base = sampleBooks().first()
        val books = (0..5).map { idx ->
            base.copy(
                id = "int_$idx",
                title = "打断测试书_$idx",
                lastReadAtMillis = 100_000L - idx * 1000L,
                progress = 0.25,
            )
        }
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 420,
                        weekSeconds = 1800,
                        monthSeconds = 3600,
                        weekDailySeconds = listOf(0, 420, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("打断测试书_1").assertIsDisplayed()

        // 1. Mid-flip chevron interruption: start Page 0 -> Page 1, reverse mid-flight back to Page 0
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("上翻查看更多最近阅读").performClick()
        composeRule.mainClock.advanceTimeBy(120L)
        composeRule.onNodeWithContentDescription("返回首页最近阅读").performClick()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("上翻查看更多最近阅读").assertIsDisplayed()
        composeRule.onNodeWithText("打断测试书_1").assertIsDisplayed()

        // 2. Mid-flip vertical drag interruption directly inside lower "最近阅读" area:
        //    start Page 0 -> Page 1, grab moving stage mid-flight below pill and drag downward -> returns to Page 0
        composeRule.mainClock.autoAdvance = false
        val pillBounds = composeRule.onNodeWithText("最近阅读").getUnclippedBoundsInRoot()
        composeRule.onNodeWithContentDescription("上翻查看更多最近阅读").performClick()
        composeRule.mainClock.advanceTimeBy(80L)
        composeRule.onRoot().performTouchInput {
            val startPt = Offset(centerX, (pillBounds.bottom + 80.dp).toPx())
            down(startPt)
            moveBy(Offset(0f, 140f))
            moveBy(Offset(0f, 160f))
            up()
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("上翻查看更多最近阅读").assertIsDisplayed()
        composeRule.onNodeWithText("打断测试书_1").assertIsDisplayed()
    }

    @Test
    fun readingNow_weekDurationTextOpticalLeftAlignedWithLabel() {
        val books = sampleBooks()
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 120,
                        weekSeconds = 3000,
                        monthSeconds = 3600,
                        weekDailySeconds = listOf(0, 120, 0, 0, 0, 0, 0),
                        palette = palette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val labelBounds = composeRule.onNodeWithText("本周累计阅读").fetchSemanticsNode().boundsInRoot
        val minutesBounds = composeRule.onNodeWithText("50 分钟").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected large minutes box to shift slightly left (or align flush) with label (${minutesBounds.left} vs ${labelBounds.left})",
            minutesBounds.left <= labelBounds.left + 1f,
        )
    }
}
