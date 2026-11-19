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
class GlassDockAndReadingNowComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleBooks(): List<BookEntry> = listOf(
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

    @Test
    fun navigationDock_displaysAllDestinationsAndDispatchesSelection() {
        var selected = -1
        val palette = darkAppPalettes[AppThemeId.wine]!!
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.width(400.dp)) {
                    FlClashNavigationDock(
                        selectedIndex = 0,
                        palette = palette,
                        hidden = false,
                        onSelected = { selected = it },
                    )
                }
            }
        }

        for (label in listOf("在读", "书架", "统计", "设置")) {
            composeRule.onAllNodesWithText(label).assertCountEquals(2)
            composeRule.onAllNodesWithText(label).onFirst().assertIsDisplayed()
        }

        composeRule.onAllNodesWithText("设置").onFirst().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(3, selected)
    }

    @Test
    fun navigationDock_unifiedAddOrbTriggersCallback() {
        var addClicks = 0
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.width(400.dp)) {
                    FlClashNavigationDock(
                        selectedIndex = 0,
                        palette = palette,
                        hidden = false,
                        onSelected = {},
                        contextualAction = DockContextualAction(
                            icon = Icons.Rounded.Add,
                            contentDescription = "添加书籍",
                            onClick = { addClicks++ },
                        ),
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("添加书籍").assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(1, addClicks)
    }

    @Test
    fun importBooksScreen_exposesMultiFileFolderAndShelfActions() {
        var filesClicks = 0
        var folderClicks = 0
        var goShelfClicks = 0
        var backClicks = 0
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)

        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    ImportBooksScreen(
                        palette = palette,
                        totalBooks = 27,
                        shelfCount = 2,
                        importActivity = ImportActivity(title = "已完成导入", detail = "新增 3 本", active = false),
                        onPickFiles = { filesClicks++ },
                        onPickFolder = { folderClicks++ },
                        onAddShelf = {},
                        onGoToShelf = { goShelfClicks++ },
                        onBack = { backClicks++ },
                    )
                }
            }
        }

        composeRule.onNodeWithText("添加书籍").assertIsDisplayed()
        composeRule.onNodeWithText("选择多本书籍").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("扫描并导入文件夹").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("前往书架浏览藏书").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()

        assertEquals(1, filesClicks)
        assertEquals(1, folderClicks)
        assertEquals(1, goShelfClicks)
        assertEquals(1, backClicks)
    }

    @Test
    fun shelfScreen_resetsSearchStateWhenTabBecomesInactive() {
        var isActive by mutableStateOf(true)
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                ShelfScreen(
                    books = sampleBooks(),
                    shelves = emptyList(),
                    palette = palette,
                    onOpenBook = {},
                    onImportFilesClick = {},
                    onImportFolderClick = {},
                    onDeleteBooks = {},
                    onMoveBooksToShelf = { _, _ -> },
                    onGroupSeries = { _, _ -> },
                    onRemoveFromSeries = {},
                    onUpdateBookMeta = { _, _, _ -> },
                    onAddShelf = {},
                    onDeleteShelf = {},
                    isActive = isActive,
                )
            }
        }

        composeRule.onNodeWithContentDescription("搜索书架").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索书名、作者或系列…").assertIsDisplayed()
        composeRule.onAllNodesWithText("收起").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("收起搜索").assertIsDisplayed()

        isActive = false
        composeRule.waitForIdle()
        isActive = true
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("搜索书名、作者或系列…").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("搜索书架").assertIsDisplayed()
    }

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
    fun safeGlassEffectState_resetsInstanceWhenActiveToggles() {
        var active by mutableStateOf(true)
        var capturedState: GlassEffectState? = null
        composeRule.setContent {
            capturedState = rememberSafeGlassEffectState(active = active)
        }

        val initialState = capturedState!!
        assertFalse(initialState.isHeld)

        active = false
        composeRule.waitForIdle()
        active = true
        composeRule.waitForIdle()

        val restoredState = requireNotNull(capturedState)
        assertNotSame(initialState, restoredState)
        assertFalse(restoredState.isHeld)
        assertEquals(0f, restoredState.pressure, 0.0001f)
    }

    @Test
    fun darkModeGlass_preservesLiftedBrightnessAndSpecularHighlight() {
        val darkPalette = darkAppPalettes[AppThemeId.wine]!!
        val captured = mutableListOf<Glass>()
        val levels = listOf(0f, 0.5f, 1f)
        composeRule.setContent {
            for (level in levels) {
                for (variant in listOf(Ios27GlassVariant.Chrome, Ios27GlassVariant.AccentPill, Ios27GlassVariant.ReaderSheet)) {
                    captured += rememberIos27Glass(
                        style = ReadingStyle(glassBlurLevel = level, glassDistortionLevel = level),
                        palette = darkPalette,
                        variant = variant,
                        appearanceOverride = GlassAppearance.Dark,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertTrue(captured.isNotEmpty())
        assertEquals(0.55f, captured.first().highlightIntensity, 0.001f)
        captured.forEach { g ->
            assertTrue("Dark glass brightness should stay lifted (>=0.36): ${g.brightness}", g.brightness >= 0.36f)
            assertTrue("Dark glass dimming should stay restrained (<=0.02): ${g.dimming}", g.dimming <= 0.021f)
            assertTrue(
                "Dark glass specular highlight should stay softened anti-wireframe ([0.55, 0.85)): ${g.highlightIntensity}",
                g.highlightIntensity >= 0.55f && g.highlightIntensity < 0.85f,
            )
        }
    }

    @Test
    fun shelfTopButtons_openDismissAndStretchWithoutSticking() {
        val palette = darkAppPalettes[AppThemeId.wine]!!
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = sampleBooks(),
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }

        // Stretching past button edge must not falsely open popover or cancel cleanly
        composeRule.onNodeWithContentDescription("排序方式").performTouchInput {
            swipeRight(startX = centerX, endX = centerX + 120f, durationMillis = 120L)
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("按书名排序").assertCountEquals(0)

        // Tap opens sort popover
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("按书名排序").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // After menu dismiss settles, both action buttons return cleanly and remain clickable
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更多操作").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("批量选择").assertDoesNotExist()
        composeRule.onNodeWithText("三列宫格").assertIsDisplayed()
        composeRule.onNodeWithText("列表视图").assertIsDisplayed()
    }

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
    fun vitroGlassPopoverMenu_dockAddBooksListsImportAndShelfActions() {
        val palette = darkAppPalettes[AppThemeId.blue]!!
        var menuOpen by mutableStateOf(true)
        var pickedFiles = 0
        var pickedFolder = 0
        var openedNewShelf = 0

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    VitroGlassPopoverMenu(
                        visible = menuOpen,
                        anchorBoundsInRoot = Rect(312f, 780f, 388f, 856f),
                        items = listOf(
                            VitroGlassPopoverItem(
                                label = "选择多本书籍",
                                icon = Icons.Rounded.UploadFile,
                                onClick = { pickedFiles++ },
                            ),
                            VitroGlassPopoverItem(
                                label = "扫描导入文件夹",
                                icon = Icons.Rounded.FolderOpen,
                                onClick = { pickedFolder++ },
                            ),
                            VitroGlassPopoverItem(
                                label = "新建书架分组",
                                icon = Icons.Rounded.LibraryAdd,
                                onClick = { openedNewShelf++ },
                            ),
                        ),
                        palette = palette,
                        onDismiss = { menuOpen = false },
                        backdrop = backdrop,
                        width = 216.dp,
                        anchorCornerDp = 31.dp,
                        anchorIcon = Icons.Rounded.Add,
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择多本书籍").assertIsDisplayed()
        composeRule.onNodeWithText("扫描导入文件夹").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, pickedFolder)
        assertEquals(0, pickedFiles)
        assertEquals(0, openedNewShelf)
        assertFalse(menuOpen)
    }

    @Test
    fun vitroGlassPopoverMenu_expandableSubmenu_togglesInPlaceAndInvokesSubAction() {
        val palette = darkAppPalettes[AppThemeId.blue]!!
        var menuOpen by mutableStateOf(true)
        var enteredBatch = 0
        var pickedFiles = 0
        var pickedFolder = 0
        var openedNewShelf = 0

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    VitroGlassPopoverMenu(
                        visible = menuOpen,
                        anchorBoundsInRoot = Rect(312f, 780f, 388f, 856f),
                        items = listOf(
                            VitroGlassPopoverItem(
                                label = "批量选择",
                                icon = Icons.Rounded.SelectAll,
                                onClick = { enteredBatch++ },
                            ),
                            VitroGlassPopoverItem(
                                label = "选择书籍导入",
                                icon = Icons.Rounded.UploadFile,
                                subItems = listOf(
                                    VitroGlassPopoverItem(
                                        label = "多选电子书文件",
                                        icon = Icons.Rounded.UploadFile,
                                        onClick = { pickedFiles++ },
                                    ),
                                    VitroGlassPopoverItem(
                                        label = "扫描导入文件夹",
                                        icon = Icons.Rounded.FolderOpen,
                                        onClick = { pickedFolder++ },
                                    ),
                                ),
                            ),
                            VitroGlassPopoverItem(
                                label = "新建书架分组",
                                icon = Icons.Rounded.LibraryAdd,
                                onClick = { openedNewShelf++ },
                            ),
                        ),
                        palette = palette,
                        onDismiss = { menuOpen = false },
                        backdrop = backdrop,
                        width = 216.dp,
                        anchorCornerDp = 31.dp,
                        anchorIcon = Icons.Rounded.Add,
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("批量选择").assertIsDisplayed()
        composeRule.onNodeWithText("选择书籍导入").assertIsDisplayed()
        composeRule.onNodeWithText("新建书架分组").assertIsDisplayed()
        composeRule.onNodeWithText("多选电子书文件").assertDoesNotExist()
        composeRule.onNodeWithText("扫描导入文件夹").assertDoesNotExist()

        composeRule.onNodeWithText("选择书籍导入").performClick()
        composeRule.waitForIdle()
        assertTrue(menuOpen)
        composeRule.onNodeWithText("多选电子书文件").assertIsDisplayed()
        composeRule.onNodeWithText("扫描导入文件夹").assertIsDisplayed()

        composeRule.onNodeWithText("多选电子书文件").performClick()
        composeRule.waitForIdle()
        assertEquals(1, pickedFiles)
        assertEquals(0, pickedFolder)
        assertEquals(0, openedNewShelf)
        assertEquals(0, enteredBatch)
        assertFalse(menuOpen)
    }

    @Test
    fun shelfScreen_seriesDrawerOpensHighDensityGridAndTogglesCompactList() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    LocalVitroBackdrop provides backdrop,
                    LocalVitroPopoverHost provides popoverHost,
                ) {
                    ShelfScreen(
                        books = sampleBooks(),
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }

        composeRule.onNodeWithText("魔女之旅").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("白石定规 · 2 卷 · 平均 17%").assertIsDisplayed()
        composeRule.onAllNodesWithText("第01卷").assertCountEquals(0)
        composeRule.onAllNodesWithText("第02卷").assertCountEquals(0)
        composeRule.onAllNodesWithText("魔女之旅 01").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("魔女之旅 02").onFirst().assertIsDisplayed()

        composeRule.onNodeWithContentDescription("切换列表视图").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("切换网格视图").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("关闭").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("白石定规 · 2 卷 · 平均 17%").assertCountEquals(0)
    }

    @Test
    fun ios27FilterPillTints_differentiatesSelectedAccentFromUnselectedPillInLightAndDark() {
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        val darkPalette = darkAppPalettes[AppThemeId.blue]!!
        var results = emptyList<Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>>()

        composeRule.setContent {
            results = listOf(
                ios27FilterPillTints(lightPalette, ReadingStyle()),
                ios27FilterPillTints(darkPalette, ReadingStyle()),
            )
        }
        composeRule.waitForIdle()

        assertEquals(2, results.size)
        results.forEach { (unselected, selected) ->
            assertTrue(
                "Selected pill tint ($selected) should carry higher blue accent than neutral ($unselected)",
                selected.blue > unselected.blue || selected != unselected,
            )
        }
    }

    @Test
    fun powerSaveMode_dropsGlassShadowAndEdgeRefractionAndComposesReadingNowCleanly() {
        val darkPalette = darkAppPalettes[AppThemeId.wine]!!
        val captured = mutableListOf<Glass>()
        val books = sampleBooks()
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                for (variant in listOf(Ios27GlassVariant.Chrome, Ios27GlassVariant.ReaderSheet)) {
                    captured += rememberIos27Glass(
                        style = ReadingStyle(),
                        palette = darkPalette,
                        variant = variant,
                        isInteractive = true,
                        appearanceOverride = GlassAppearance.Dark,
                    )
                }
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    ReadingNowScreen(
                        books = books,
                        todaySeconds = 1200,
                        weekSeconds = 2400,
                        monthSeconds = 3600,
                        weekDailySeconds = listOf(1200, 0, 0, 0, 0, 0, 0),
                        palette = darkPalette,
                        onOpenBook = {},
                        onOpenShelf = {},
                        onOpenStats = {},
                        onToggleBrightness = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(2, captured.size)
        captured.forEach { glass ->
            assertEquals(0f, glass.shadowOpacity, 0.0001f)
            assertEquals(0.dp, glass.shadowRadius)
            assertEquals(0.dp, glass.refractionAmount)
            assertEquals(0.dp, glass.refractionHeight)
            assertEquals(0f, glass.dispersion, 0.0001f)
            assertEquals(1f, glass.magnification, 0.0001f)
            assertFalse(glass.isInteractive)
            assertTrue("Blur radius should stay non-zero downsampled", glass.blurRadius > 0.dp)
        }
        composeRule.onNodeWithText("继续阅读 · ", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("最近阅读").assertIsDisplayed()
    }

    @Test
    fun flClashNavigationDock_togglesContextualOrbAndTabSelectionAcrossResizes() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var selectedIndex by mutableStateOf(0)
        var showAction by mutableStateOf(false)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val action = if (showAction) {
                DockContextualAction(
                    icon = Icons.Rounded.Add,
                    contentDescription = "添加书籍",
                    onClick = {},
                )
            } else {
                null
            }
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.width(412.dp)) {
                    FlClashNavigationDock(
                        selectedIndex = selectedIndex,
                        palette = palette,
                        hidden = false,
                        onSelected = { selectedIndex = it },
                        contextualAction = action,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("在读").onFirst().assertIsDisplayed()

        // Switch from 336dp pill (no orb) to 284dp pill (with orb) while advancing selected tab
        selectedIndex = 1
        showAction = true
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("添加书籍").assertIsDisplayed()

        // Collapse orb back while changing tab again
        selectedIndex = 2
        showAction = false
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("统计").onFirst().assertIsDisplayed()
    }

    @Test
    fun flClashNavigationDock_hiddenAndRevealTransitionsSettleWithoutSpinning() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var hidden by mutableStateOf(true)
        var selectedIndex by mutableStateOf(0)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.width(412.dp)) {
                    FlClashNavigationDock(
                        selectedIndex = selectedIndex,
                        palette = palette,
                        hidden = hidden,
                        onSelected = { selectedIndex = it },
                    )
                }
            }
        }

        // Hidden state must suspend cleanly without infinite pointer-input re-entry
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()

        // Reveal back to visible and verify idle + interaction settle smoothly
        hidden = false
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("书架").onFirst().assertIsDisplayed()

        // Hide again mid-session and settle
        hidden = true
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
    }

    @Test
    fun flClashNavigationDock_offscreenSettledUnmountsChromeAndReportsCallback() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = false)
        var hidden by mutableStateOf(false)
        var selectedIndex by mutableStateOf(0)
        var settledCallback by mutableStateOf<Boolean?>(null)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.width(412.dp)) {
                    FlClashNavigationDock(
                        selectedIndex = selectedIndex,
                        palette = palette,
                        hidden = hidden,
                        onSelected = { selectedIndex = it },
                        onOffscreenSettledChanged = { settledCallback = it },
                    )
                }
            }
        }

        composeRule.waitForIdle()
        assertEquals(false, settledCallback)
        composeRule.onAllNodesWithText("书架").onFirst().assertIsDisplayed()

        // Once hidden animation settles offscreen (>= 1.50f), dock detaches its glass chrome tree.
        hidden = true
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.waitForIdle()
        assertEquals(true, settledCallback)
        composeRule.onAllNodesWithText("书架").assertCountEquals(0)

        // Revealing brings the dock back cleanly and resets settled flag.
        hidden = false
        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.waitForIdle()
        assertEquals(false, settledCallback)
        composeRule.onAllNodesWithText("书架").onFirst().assertIsDisplayed()
    }

    @Test
    fun flClashNavigationDock_unmountWhenOffscreenFalseRetainsWarmTreeAndRevealsCleanly() {
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = false)
        var hidden by mutableStateOf(false)
        var selectedIndex by mutableStateOf(1)
        var settledCallback by mutableStateOf<Boolean?>(null)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.width(412.dp)) {
                    FlClashNavigationDock(
                        selectedIndex = selectedIndex,
                        palette = palette,
                        hidden = hidden,
                        onSelected = { selectedIndex = it },
                        onOffscreenSettledChanged = { settledCallback = it },
                        unmountWhenOffscreen = false,
                    )
                }
            }
        }

        composeRule.waitForIdle()
        assertEquals(false, settledCallback)
        composeRule.onAllNodesWithText("书架").onFirst().assertIsDisplayed()

        // Once hidden settles offscreen with unmountWhenOffscreen = false, callback reports true
        // while the chrome tree stays mounted warm (no destroy/reattach churn).
        hidden = true
        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.waitForIdle()
        assertEquals(true, settledCallback)
        assertTrue(composeRule.onAllNodesWithText("书架").fetchSemanticsNodes().isNotEmpty())

        // Revealing brings the warm dock back cleanly and rapidly resets settled flag.
        hidden = false
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        assertEquals(false, settledCallback)
        composeRule.onAllNodesWithText("书架").onFirst().assertIsDisplayed()
    }

    @Test
    fun ios27GlassSurface_powerSaveFallsBackAcrossAllVariants() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = style.resolvePalette(isLight = true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                LocalPowerSaveMode provides true,
                LocalVitroBackdrop provides backdrop,
            ) {
                Column(modifier = Modifier.width(320.dp)) {
                    Ios27GlassVariant.entries.forEach { variant ->
                        Box(
                            modifier = Modifier
                                .size(width = 160.dp, height = 44.dp)
                                .ios27GlassSurface(
                                    shape = RoundedCornerShape(14.dp),
                                    palette = palette,
                                    style = style,
                                    variant = variant,
                                    backdrop = backdrop,
                                ),
                        ) {
                            Text(text = "ps_${variant.name}")
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        Ios27GlassVariant.entries.forEach { variant ->
            composeRule.onNodeWithText("ps_${variant.name}").assertIsDisplayed()
        }
    }

    @Test
    fun shelfScreen_seriesDrawerAndCoverCardsRenderAcrossNormalAndPowerSave() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = style.resolvePalette(isLight = true)
        var powerSave by mutableStateOf(false)
        var drawerOpenState by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                LocalPowerSaveMode provides powerSave,
            ) {
                ShelfScreen(
                    books = sampleBooks(),
                    shelves = emptyList(),
                    palette = palette,
                    onOpenBook = {},
                    onImportFilesClick = {},
                    onImportFolderClick = {},
                    onDeleteBooks = {},
                    onMoveBooksToShelf = { _, _ -> },
                    onGroupSeries = { _, _ -> },
                    onRemoveFromSeries = {},
                    onUpdateBookMeta = { _, _, _ -> },
                    onAddShelf = {},
                    onDeleteShelf = {},
                    onSeriesSheetOpenChanged = { drawerOpenState = it },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("2 卷").assertCountEquals(0)
        composeRule.onNodeWithText("共 2 卷 · 17%").assertIsDisplayed()

        // Open series drawer in Normal mode -> renders SeriesVolumeGridTile without sheetBackdrop
        composeRule.onAllNodesWithText("魔女之旅").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(drawerOpenState)

        // Toggle drawer grid -> list mode (SeriesVolumeRow) and switch to PowerSave mode
        composeRule.onNodeWithContentDescription("切换列表视图").performClick()
        powerSave = true
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭").performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertFalse(drawerOpenState)
    }

    @Test
    fun rememberIos27Glass_keepsBlurTapsCapAndMergesCardAndFusibleCardMaterial() {
        val densityScale = 2.625f // 420dpi emulator/Phone density
        val levels = listOf(0f, 0.5f, 1f)
        val captured = mutableMapOf<Triple<Boolean, Float, Ios27GlassVariant>, Glass>()
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = densityScale)) {
                for (powerSave in listOf(false, true)) {
                    for (level in levels) {
                        val style = ReadingStyle(
                            appTheme = AppThemeId.blue,
                            glassBlurLevel = level,
                            glassDistortionLevel = level,
                        )
                        val palette = style.resolvePalette(isLight = !powerSave)
                        CompositionLocalProvider(
                            LocalPowerSaveMode provides powerSave,
                            LocalReadingStyle provides style,
                        ) {
                            for (variant in Ios27GlassVariant.entries) {
                                captured[Triple(powerSave, level, variant)] = rememberIos27Glass(
                                    style = style,
                                    palette = palette,
                                    variant = variant,
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        for (powerSave in listOf(false, true)) {
            for (level in levels) {
                for (variant in Ios27GlassVariant.entries) {
                    val g = captured.getValue(Triple(powerSave, level, variant))
                    val blurPx = g.blurRadius.value * densityScale
                    assertTrue(
                        "Expected BlurTaps cap <= 17.0px for $variant/$level/$powerSave, was $blurPx",
                        blurPx <= 17.01f,
                    )
                    assertEquals(0f, g.dispersion, 0.0001f)
                    if (powerSave ||
                        variant == Ios27GlassVariant.Card ||
                        variant == Ios27GlassVariant.FusibleCard ||
                        variant == Ios27GlassVariant.SubtlePill ||
                        variant == Ios27GlassVariant.AccentPill
                    ) {
                        assertEquals(0f, g.shadowOpacity, 0.0001f)
                        assertEquals(0f, g.shadowRadius.value, 0.0001f)
                    }
                }
                val card = captured.getValue(Triple(powerSave, level, Ios27GlassVariant.Card))
                val fusible = captured.getValue(Triple(powerSave, level, Ios27GlassVariant.FusibleCard))
                assertEquals(card.blurRadius.value, fusible.blurRadius.value, 0.0001f)
                assertEquals(card.refractionHeight.value, fusible.refractionHeight.value, 0.0001f)
                assertEquals(card.refractionAmount.value, fusible.refractionAmount.value, 0.0001f)
                assertEquals(card.magnification, fusible.magnification, 0.0001f)
                assertEquals(card.shadowRadius.value, fusible.shadowRadius.value, 0.0001f)
                assertEquals(card.shadowOffset.value, fusible.shadowOffset.value, 0.0001f)
                assertEquals(card.shadowOpacity, fusible.shadowOpacity, 0.0001f)
            }
        }
    }

    @Test
    fun vitroInteractiveCard_supportsVerticalOnlyScrollHandoffAndClickAcrossPowerSave() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = style.resolvePalette(isLight = true)
        var powerSave by mutableStateOf(false)
        val clicked = mutableListOf<Int>()
        val itemsList = (1..8).toList()
        var listStateRef: androidx.compose.foundation.lazy.LazyListState? = null

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val rowState = rememberLazyListState()
            listStateRef = rowState
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                LocalPowerSaveMode provides powerSave,
                LocalVitroBackdrop provides backdrop,
            ) {
                LazyRow(
                    state = rowState,
                    modifier = Modifier.size(width = 360.dp, height = 140.dp),
                ) {
                    items(itemsList, key = { it }) { idx ->
                        Box(
                            modifier = Modifier
                                .size(width = 180.dp, height = 120.dp)
                                .testTag("recent_card_$idx")
                                .vitroInteractiveCard(
                                    shape = RoundedCornerShape(16.dp),
                                    palette = palette,
                                    style = style,
                                    variant = Ios27GlassVariant.Card,
                                    backdrop = backdrop,
                                    verticalOnly = true,
                                    maxPullDp = 10.dp,
                                    onClick = { clicked.add(idx) },
                                ),
                        ) {
                            Text(text = "recent_card_$idx")
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recent_card_1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1), clicked)

        // Horizontal swipe must be handed off smoothly to LazyRow without being swallowed
        composeRule.onNodeWithTag("recent_card_2").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        val stateAfter = listStateRef!!
        assertTrue(
            "Expected LazyRow to scroll after horizontal swipe, idx=${stateAfter.firstVisibleItemIndex} off=${stateAfter.firstVisibleItemScrollOffset}",
            stateAfter.firstVisibleItemIndex > 0 || stateAfter.firstVisibleItemScrollOffset > 0,
        )
        composeRule.onNodeWithTag("recent_card_3").assertIsDisplayed()

        // Switching to PowerSave preserves click interaction without glass overhead
        powerSave = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recent_card_3").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1, 3), clicked)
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
    fun shelfScreen_searchBarExpandAndCollapseMoveGridInLockstepWithCategoryBar() {
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides ReadingStyle(),
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = sampleBooks(),
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val initialBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
        val initialTabTop = composeRule.onAllNodesWithText("全部", substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithContentDescription("搜索书架").performClick()
            composeRule.mainClock.advanceTimeBy(96L)
            val midBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
            val midTabTop = composeRule.onAllNodesWithText("全部", substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top

            composeRule.mainClock.advanceTimeBy(450L)
            val expandedBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
            val expandedTabTop = composeRule.onAllNodesWithText("全部", substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top

            assertTrue("Expected grid item to move down mid-expand ($initialBookTop -> $midBookTop -> $expandedBookTop)", midBookTop > initialBookTop + 5f && expandedBookTop > midBookTop + 5f)
            val midDeltaDiff = kotlin.math.abs((midBookTop - initialBookTop) - (midTabTop - initialTabTop))
            assertTrue("Expected mid-expand grid shift to match category bar shift within 2px, diff=$midDeltaDiff", midDeltaDiff <= 2f)
            val expandTabDelta = expandedTabTop - initialTabTop
            val expandBookDelta = expandedBookTop - initialBookTop
            assertTrue(
                "Expected grid expand shift ($expandBookDelta) to match category bar shift ($expandTabDelta)",
                kotlin.math.abs(expandBookDelta - expandTabDelta) <= 2f,
            )

            // Collapse using the × orb and confirm smooth return (not instant snap in 1 frame)
            composeRule.onNodeWithContentDescription("收起搜索").performClick()
            composeRule.mainClock.advanceTimeBy(96L)
            val midCollapseBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
            val midCollapseTabTop = composeRule.onAllNodesWithText("全部", substring = true).onFirst().fetchSemanticsNode().boundsInRoot.top
            assertTrue(
                "Expected grid item to glide smoothly up on collapse ($expandedBookTop -> $midCollapseBookTop -> $initialBookTop)",
                midCollapseBookTop < expandedBookTop - 5f && midCollapseBookTop > initialBookTop + 5f,
            )
            val midCollapseDiff = kotlin.math.abs((midCollapseBookTop - initialBookTop) - (midCollapseTabTop - initialTabTop))
            assertTrue("Expected mid-collapse grid shift to match category bar shift within 2px, diff=$midCollapseDiff", midCollapseDiff <= 2f)

            composeRule.mainClock.advanceTimeBy(450L)
            val finalBookTop = composeRule.onAllNodesWithText("魔女之旅").onFirst().fetchSemanticsNode().boundsInRoot.top
            assertTrue(
                "Expected grid item to return to initial Y ($initialBookTop), got $finalBookTop",
                kotlin.math.abs(finalBookTop - initialBookTop) <= 2f,
            )
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun shelfScreen_seriesModalCloseUpdatesOpenImmediately_andKeepsStackBoundsZeroAlphaAfterCollapse() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = darkAppPalettes[AppThemeId.blue]!!
        val seriesBook = sampleBooks().first { it.title.contains("魔女") }
        var sheetOpen by mutableStateOf(false)
        var sheetRendered by mutableStateOf(false)
        var boundsResolver: ((String) -> Rect?)? = null
        var alphaResolver: ((String) -> Float)? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = sampleBooks(),
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        onRegisterBoundsResolver = { boundsResolver = it },
                        onRegisterClosingAlphaResolver = { alphaResolver = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("魔女之旅").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        assertTrue(sheetRendered)

        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithContentDescription("关闭").performClick()
            composeRule.mainClock.advanceTimeBy(32L)
            assertFalse("Expected sheetOpen to flip false immediately on close", sheetOpen)
            assertTrue("Expected sheetRendered to remain true while collapsing", sheetRendered)

            composeRule.mainClock.advanceTimeBy(550L)
            assertFalse("Expected sheetRendered to flip false once collapsed", sheetRendered)
            val resolvedRect = boundsResolver?.invoke(seriesBook.id)
            val resolvedAlpha = alphaResolver?.invoke(seriesBook.id) ?: -1f
            assertTrue("Expected stack bounds fallback after collapse, got $resolvedRect", resolvedRect != null && resolvedRect.width >= 8f)
            assertEquals(0f, resolvedAlpha, 0.001f)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun shelfBookBlock_cachesProgressLastReadAndImportedMetadata() {
        val books = listOf(
            sampleBooks()[0].copy(progress = 0.4, lastReadAtMillis = null, importedAtMillis = 100L),
            sampleBooks()[1].copy(progress = 0.8, lastReadAtMillis = 900L, importedAtMillis = 250L),
        )
        val block = ShelfBookBlock(
            key = "series::test",
            title = "测试系列",
            author = "作者",
            books = books,
        )
        assertEquals(0.6, block.progress, 0.0001)
        assertEquals(900L, block.lastReadAtMillis)
        assertEquals(250L, block.importedAtMillis)

        val emptyBlock = ShelfBookBlock("empty", "空", "", emptyList())
        assertEquals(0.0, emptyBlock.progress, 0.0001)
        assertEquals(null, emptyBlock.lastReadAtMillis)
        assertEquals(0L, emptyBlock.importedAtMillis)
    }

    @Test
    fun shelfScreen_acceleratedSeriesClose_collapsesQuicklyViaDismissCallback() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = darkAppPalettes[AppThemeId.blue]!!
        var sheetOpen by mutableStateOf(false)
        var sheetRendered by mutableStateOf(false)
        var accelerateClose by mutableStateOf(false)
        var dismissSeries: (() -> Unit)? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = sampleBooks(),
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        accelerateSeriesClose = accelerateClose,
                        onRegisterSeriesDismiss = { dismissSeries = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("魔女之旅").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        assertTrue(sheetRendered)
        assertTrue(dismissSeries != null)

        composeRule.mainClock.autoAdvance = false
        try {
            accelerateClose = true
            composeRule.runOnIdle { dismissSeries?.invoke() }
            composeRule.mainClock.advanceTimeBy(32L)
            assertFalse("Expected sheetOpen to flip false immediately on double-back dismiss", sheetOpen)
            assertTrue("Expected sheetRendered to remain true mid-collapse at 32ms", sheetRendered)

            composeRule.mainClock.advanceTimeBy(100L)
            assertTrue("Expected curved double-back collapse to stay smoothly animating past 130ms", sheetRendered)

            composeRule.mainClock.advanceTimeBy(320L)
            assertFalse("Expected accelerated double-back collapse to settle cleanly within ~450ms", sheetRendered)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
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
    fun shelfScreen_multiSeriesSwitchingAndRecentReordering_worksCleanlyAcrossDoubleBack() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = darkAppPalettes[AppThemeId.blue]!!
        fun mkBook(id: String, title: String, lastRead: Long) = BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = listOf(ReaderChapter(title = "第一章", href = "ch1.xhtml", filePath = "ch1.xhtml")),
            progress = 0.2,
            lastReadAtMillis = lastRead,
        )

        var booksState by mutableStateOf(
            listOf(
                mkBook("a1", "魔女之旅 第1卷", 1_700_000_300_000L),
                mkBook("a2", "魔女之旅 第2卷", 1_700_000_250_000L),
                mkBook("b1", "无职转生 第1卷", 1_700_000_100_000L),
                mkBook("b2", "无职转生 第2卷", 1_700_000_050_000L),
            ),
        )
        var openedBookIds = mutableListOf<String>()
        var sheetOpen by mutableStateOf(false)
        var sheetRendered by mutableStateOf(false)
        var readerActive by mutableStateOf(false)
        var accelerateClose by mutableStateOf(false)
        var dismissSeries: (() -> Unit)? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = booksState,
                        shelves = emptyList(),
                        palette = palette,
                        onOpenBook = { book ->
                            openedBookIds.add(book.id)
                            readerActive = true
                        },
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        accelerateSeriesClose = accelerateClose,
                        isReaderOverlayActive = readerActive,
                        onRegisterSeriesDismiss = { dismissSeries = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Cycle 1: open series B ("无职转生"), tap Vol 2, simulate double-back + Recent timestamp bump
        composeRule.onAllNodesWithText("无职转生").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        // Toggle animated grid/list orb button inside SeriesModal
        composeRule.onNodeWithContentDescription("切换列表视图").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("切换网格视图").performClick()
        composeRule.waitForIdle()

        val seriesBNodes = composeRule.onAllNodes(hasText("无职转生 第2卷") and hasClickAction())
        seriesBNodes[seriesBNodes.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("b2"), openedBookIds)

        accelerateClose = true
        composeRule.runOnIdle { dismissSeries?.invoke() }
        composeRule.mainClock.advanceTimeBy(280L)
        composeRule.waitForIdle()
        readerActive = false
        accelerateClose = false
        booksState = booksState.map {
            if (it.id == "b2") it.copy(lastReadAtMillis = 1_700_000_900_000L, progress = 0.5) else it
        }
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        assertFalse(sheetRendered)

        // Cycle 2: immediately open series A ("魔女之旅"), tap Vol 1 inside modal, rapid double-back settle
        composeRule.onAllNodesWithText("魔女之旅").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        val seriesANodes = composeRule.onAllNodes(hasText("魔女之旅 第1卷") and hasClickAction())
        seriesANodes[seriesANodes.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("b2", "a1"), openedBookIds)

        accelerateClose = true
        composeRule.runOnIdle { dismissSeries?.invoke() }
        composeRule.mainClock.advanceTimeBy(280L)
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        assertFalse(sheetRendered)
    }

    @Test
    fun shelfScreen_preservesGlassAndSettlesFastCloseAcrossRecentSortReorderAndTabSwitch() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = style.resolvePalette(isLight = true)
        fun mkBook(id: String, title: String, lastRead: Long, shelfName: String? = null) = BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = listOf(ReaderChapter(title = "第一章", href = "ch1.xhtml", filePath = "ch1.xhtml")),
            progress = 0.2,
            lastReadAtMillis = lastRead,
            shelfName = shelfName,
        )

        var booksState by mutableStateOf(
            listOf(
                mkBook("a1", "魔女之旅 第1卷", 1_700_000_300_000L),
                mkBook("a2", "魔女之旅 第2卷", 1_700_000_250_000L),
                mkBook("b1", "无职转生 第1卷", 1_700_000_100_000L, shelfName = "轻小说"),
                mkBook("b2", "无职转生 第2卷", 1_700_000_050_000L, shelfName = "轻小说"),
            ),
        )
        var sheetOpen by mutableStateOf(false)
        var sheetRendered by mutableStateOf(false)
        var isVisible by mutableStateOf(true)
        var readerOverlayActive by mutableStateOf(false)
        var accelerateClose by mutableStateOf(false)
        var dismissSeries: (() -> Unit)? = null

        composeRule.setContent {
            val sharedBackdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalPowerSaveMode provides false,
                LocalReadingStyle provides style,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    ShelfScreen(
                        books = booksState,
                        shelves = listOf("轻小说"),
                        palette = palette,
                        onOpenBook = {
                            readerOverlayActive = true
                            isVisible = false
                        },
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        accelerateSeriesClose = accelerateClose,
                        isReaderOverlayActive = readerOverlayActive,
                        onRegisterSeriesDismiss = { dismissSeries = it },
                        isActive = true,
                        isVisible = isVisible,
                        sharedBackdrop = sharedBackdrop,
                        requireDockBackdrop = isVisible,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Open series under Normal Glass mode and launch Vol 2 -> overlay sets isVisible = false
        composeRule.onAllNodesWithText("无职转生").onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue(sheetOpen)

        val seriesBNodes = composeRule.onAllNodes(hasText("无职转生 第2卷") and hasClickAction())
        seriesBNodes[seriesBNodes.fetchSemanticsNodes().lastIndex].performClick()
        composeRule.waitForIdle()
        assertTrue(readerOverlayActive)
        assertFalse(isVisible)

        // Rapid double-back closes Reader and SeriesModal cleanly within 220ms under Normal Glass
        accelerateClose = true
        composeRule.runOnIdle { dismissSeries?.invoke() }
        composeRule.mainClock.advanceTimeBy(220L)
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        assertFalse(sheetRendered)

        isVisible = true
        readerOverlayActive = false
        accelerateClose = false
        // Reorder via Recent timestamp bump and verify ShelfTabSwitchKey + tab switching stay accurate
        booksState = booksState.map {
            if (it.id == "b2") it.copy(lastReadAtMillis = 1_700_000_900_000L, progress = 0.65) else it
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("无职转生").onFirst().assertIsDisplayed()

        composeRule.onAllNodesWithText("在读", substring = true).onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("无职转生").onFirst().assertIsDisplayed()

        composeRule.onAllNodesWithText("未读", substring = true).onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("全部", substring = true).onFirst().performClick()
        composeRule.mainClock.advanceTimeBy(320L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("魔女之旅").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("无职转生").onFirst().assertIsDisplayed()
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
    fun shelfScreen_cachedSeriesCovers_openCloseAndStatsScreenBoxReplacementComposeCleanly() {
        val rawBmp = Bitmap.createBitmap(16, 24, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.rgb(64, 120, 210))
        }
        val thumb = rawBmp.asImageBitmap()
        fun mkSeriesBook(id: String, title: String, series: String, lastRead: Long) = BookEntry(
            id = id,
            title = title,
            author = "作者",
            format = BookFormat.epub,
            bookDir = "/tmp/$id",
            sourcePath = "/tmp/$id.epub",
            importedAtMillis = 1_700_000_000_000L,
            chapters = listOf(ReaderChapter(title = "第一章", href = "ch1.xhtml", filePath = "ch1.xhtml")),
            coverPath = "/tmp/$id.jpg",
            progress = 0.25,
            lastReadAtMillis = lastRead,
            seriesOverride = series,
        )
        val initialBooks = listOf(
            mkSeriesBook("cached-majo-1", "魔女之旅 01", "魔女之旅", 100L),
            mkSeriesBook("cached-majo-2", "魔女之旅 02", "魔女之旅", 90L),
            mkSeriesBook("cached-mushoku-1", "无职转生 01", "无职转生", 200L),
            mkSeriesBook("cached-mushoku-2", "无职转生 02", "无职转生", 190L),
        )
        initialBooks.forEach { CoverAssetCache.putThumbIfAbsent(it.id, it.coverPath, thumb) }

        var booksState by mutableStateOf(initialBooks)
        var sheetOpen = false
        var sheetRendered = false
        var accelerateClose by mutableStateOf(false)
        var dismissSeries: (() -> Unit)? = null
        var showStats by mutableStateOf(false)
        val palette = darkAppPalettes[AppThemeId.blue]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    ShelfScreen(
                        books = booksState,
                        shelves = listOf("轻小说"),
                        palette = palette,
                        onOpenBook = {},
                        onImportFilesClick = {},
                        onImportFolderClick = {},
                        onDeleteBooks = {},
                        onMoveBooksToShelf = { _, _ -> },
                        onGroupSeries = { _, _ -> },
                        onRemoveFromSeries = {},
                        onUpdateBookMeta = { _, _, _ -> },
                        onAddShelf = {},
                        onDeleteShelf = {},
                        onSeriesSheetOpenChanged = { sheetOpen = it },
                        onSeriesSheetRenderedChanged = { sheetRendered = it },
                        accelerateSeriesClose = accelerateClose,
                        onRegisterSeriesDismiss = { dismissSeries = it },
                        isActive = !showStats,
                        isVisible = !showStats,
                    )
                    if (showStats) {
                        StatsScreen(
                            books = booksState,
                            dailyTotals = mapOf("2026-11-15" to 900),
                            bookStats = emptyMap(),
                            palette = palette,
                            onOpenBook = {},
                            onOpenDetail = {},
                            sharedBackdrop = backdrop,
                            isVisible = true,
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("魔女之旅").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(sheetOpen)
        composeRule.onNodeWithText("魔女之旅 02").assertIsDisplayed()

        accelerateClose = true
        composeRule.runOnIdle { dismissSeries?.invoke() }
        composeRule.waitForIdle()
        assertFalse(sheetOpen)
        assertFalse(sheetRendered)

        booksState = booksState.map {
            if (it.id == "cached-majo-2") it.copy(lastReadAtMillis = 999L) else it
        }
        showStats = true
        composeRule.waitForIdle()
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
    fun shelfScreen_initialBooksArrivalDoesNotLingerEmptyPlaceholder() {
        val palette = darkAppPalettes[AppThemeId.wine]!!
        var booksState by mutableStateOf<List<BookEntry>>(emptyList())
        var loadingState by mutableStateOf(true)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                ShelfScreen(
                    books = booksState,
                    shelves = emptyList(),
                    palette = palette,
                    onOpenBook = {},
                    onImportFilesClick = {},
                    onImportFolderClick = {},
                    onDeleteBooks = {},
                    onMoveBooksToShelf = { _, _ -> },
                    onGroupSeries = { _, _ -> },
                    onRemoveFromSeries = {},
                    onUpdateBookMeta = { _, _, _ -> },
                    onAddShelf = {},
                    onDeleteShelf = {},
                    isBooksLoading = loadingState,
                )
            }
        }

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("导入你的第一本书").assertCountEquals(0)

        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot {
                booksState = sampleBooks()
                loadingState = false
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("导入你的第一本书").assertCountEquals(0)
        composeRule.onNodeWithText("2 本").assertIsDisplayed()
    }

    @Test
    fun shelfScreen_emptyToPopulatedSnapSkipsFadeOutDelay() {
        val palette = darkAppPalettes[AppThemeId.wine]!!
        var booksState by mutableStateOf<List<BookEntry>>(emptyList())

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalReadingStyle provides ReadingStyle()) {
                ShelfScreen(
                    books = booksState,
                    shelves = emptyList(),
                    palette = palette,
                    onOpenBook = {},
                    onImportFilesClick = {},
                    onImportFolderClick = {},
                    onDeleteBooks = {},
                    onMoveBooksToShelf = { _, _ -> },
                    onGroupSeries = { _, _ -> },
                    onRemoveFromSeries = {},
                    onUpdateBookMeta = { _, _, _ -> },
                    onAddShelf = {},
                    onDeleteShelf = {},
                    isVisible = false,
                    isBooksLoading = false,
                )
            }
        }

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导入你的第一本书").assertExists()

        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { booksState = sampleBooks() }
        }
        // Only 1 frame (< 17ms) — must immediately swap out empty placeholder without lingering 140ms fadeOut.
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("导入你的第一本书").assertCountEquals(0)
        composeRule.onNodeWithText("2 本").assertExists()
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
    fun vitroGlassPopoverMenu_opensClosesAndReopensCleanlyAfterRecompositionIsolation() {
        var visible by mutableStateOf(false)
        var presenting by mutableStateOf(false)
        var latestOrbVis = 1f
        var actionClicks = 0
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val hostState = rememberVitroPopoverHostState()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
                LocalVitroPopoverHost provides hostState,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    VitroGlassPopoverMenu(
                        visible = visible,
                        anchorBoundsInRoot = Rect(310f, 790f, 368f, 848f),
                        items = listOf(
                            VitroGlassPopoverItem(label = "批量选择", icon = Icons.Rounded.LibraryAdd) {
                                actionClicks++
                            },
                            VitroGlassPopoverItem(label = "扫描导入文件夹", icon = Icons.Rounded.FolderOpen) {
                                actionClicks++
                            },
                        ),
                        palette = palette,
                        anchorCornerDp = 29.dp,
                        anchorIcon = Icons.Rounded.Add,
                        onDismiss = { visible = false },
                        onPresentingChanged = { presenting = it },
                        onOrbVisibilityChanged = { latestOrbVis = it },
                    )
                    VitroPopoverOverlayHost(hostState = hostState, fallbackBackdrop = backdrop)
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        assertFalse(presenting)
        assertEquals(1f, latestOrbVis, 0.02f)

        // Open menu
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { visible = true }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertTrue("Expected presenting=true after opening", presenting)
        assertEquals(0f, latestOrbVis, 0.02f)
        composeRule.onNodeWithText("批量选择").assertIsDisplayed()
        composeRule.onNodeWithText("扫描导入文件夹").assertIsDisplayed()

        // Close menu and let spring settle back to orb
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { visible = false }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertFalse("Expected presenting=false after closing settle", presenting)
        assertEquals(1f, latestOrbVis, 0.02f)

        // Reopen again -> must still measure and click properly
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { visible = true }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("批量选择").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        assertEquals(1, actionClicks)
        assertFalse(visible)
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
    fun vitroGlassPopoverMenu_withDockHideOrbProvider_avoidsPerFrameMenuAndDockRecompositions() {
        var showMenu by mutableStateOf(false)
        var presenting by mutableStateOf(false)
        var orbVisibility by mutableFloatStateOf(1f)
        var dockScopeCompositions = 0
        var anchorBounds by mutableStateOf<Rect?>(null)
        var clickedCount = 0

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val rootBackdrop = rememberGlassBackdrop()
            val hostState = rememberVitroPopoverHostState()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            val stableAction = remember {
                DockContextualAction(
                    icon = Icons.Rounded.Add,
                    contentDescription = "添加书籍",
                    onClick = { showMenu = !showMenu },
                    onAnchorBoundsChanged = { anchorBounds = it },
                    hideOrb = false,
                    hideOrbProvider = { presenting },
                    orbVisibilityProvider = { orbVisibility },
                )
            }
            val menuItems = remember {
                listOf(
                    VitroGlassPopoverItem(label = "批量选择", icon = Icons.Rounded.LibraryAdd) { clickedCount++ },
                    VitroGlassPopoverItem(label = "扫描导入文件夹", icon = Icons.Rounded.FolderOpen) { clickedCount++ },
                )
            }
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides rootBackdrop,
                LocalVitroPopoverHost provides hostState,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .glassBackdrop(rootBackdrop),
                    ) {
                        SideEffect {
                            dockScopeCompositions++
                        }
                        FlClashNavigationDock(
                            selectedIndex = 0,
                            palette = palette,
                            hidden = false,
                            onSelected = {},
                            contextualAction = stableAction,
                            backdrop = rootBackdrop,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                        )
                    }
                    VitroPopoverOverlayHost(hostState = hostState, fallbackBackdrop = rootBackdrop)
                    VitroGlassPopoverMenu(
                        visible = showMenu,
                        anchorBoundsInRoot = anchorBounds,
                        items = menuItems,
                        palette = palette,
                        anchorCornerDp = 29.dp,
                        anchorIcon = Icons.Rounded.Add,
                        backdrop = rootBackdrop,
                        onDismiss = { showMenu = false },
                        onPresentingChanged = { presenting = it },
                        onOrbVisibilityChanged = { orbVisibility = it },
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        val baselineDockCompositions = dockScopeCompositions

        // Open menu and step frame-by-frame across the entire spring
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { showMenu = true }
        }
        repeat(20) {
            composeRule.mainClock.advanceTimeBy(16L)
        }
        composeRule.waitForIdle()
        assertTrue("Expected presenting=true when popover opens", presenting)
        assertEquals(0f, orbVisibility, 0.02f)
        composeRule.onNodeWithText("批量选择").assertIsDisplayed()

        // Close menu and step frame-by-frame across close spring
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { showMenu = false }
        }
        repeat(25) {
            composeRule.mainClock.advanceTimeBy(16L)
        }
        composeRule.waitForIdle()
        assertFalse("Expected presenting=false after close settle", presenting)
        assertEquals(1f, orbVisibility, 0.02f)

        // With hideOrbProvider + stable DockContextualAction, Dock outer scope must NOT recompose across 45 spring frames
        assertTrue(
            "Expected minimal Dock outer recompositions (<= 2 above baseline $baselineDockCompositions), got $dockScopeCompositions",
            dockScopeCompositions - baselineDockCompositions <= 2,
        )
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
    fun vitroInteractiveCard_withFloatingCapsuleChrome_rendersAndClicksAcrossModes() {
        var clicks = 0
        var isLight by mutableStateOf(true)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = isLight)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(220.dp, 80.dp)) {
                    Box(
                        modifier = Modifier
                            .size(140.dp, 32.dp)
                            .vitroInteractiveCard(
                                shape = androidx.compose.foundation.shape.CircleShape,
                                variant = Ios27GlassVariant.Chrome,
                                palette = palette,
                                backdrop = backdrop,
                                showFloatingCapsuleChrome = true,
                                onClick = { clicks++ },
                            ),
                    ) {
                        androidx.compose.material3.Text("胶囊标签")
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("胶囊标签").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)

        isLight = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("胶囊标签").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(2, clicks)
    }

    @Test
    fun dock_suspendBackgroundBlurDuringTabTransition_keepsTabsAndContextualActionInteractive() {
        var selected by mutableIntStateOf(0)
        var actionClicks = 0
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 120.dp)) {
                    FlClashNavigationDock(
                        selectedIndex = selected,
                        palette = palette,
                        hidden = false,
                        backdrop = backdrop,
                        suspendBackgroundBlur = true,
                        onSelected = { selected = it },
                        contextualAction = DockContextualAction(
                            icon = androidx.compose.material.icons.Icons.Rounded.Add,
                            contentDescription = "添加书籍",
                            onClick = { actionClicks++ },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("书架").onFirst().assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(1, selected)

        composeRule.onNodeWithContentDescription("添加书籍").assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(1, actionClicks)
    }

    @Test
    fun vitroInteractiveCard_withFloatingCapsuleChrome_inPowerSaveMode_rendersAndClicks() {
        var clicks = 0
        var isLight by mutableStateOf(true)
        composeRule.setContent {
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = isLight)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalPowerSaveMode provides true,
            ) {
                Box(modifier = Modifier.size(220.dp, 80.dp)) {
                    Box(
                        modifier = Modifier
                            .size(140.dp, 32.dp)
                            .vitroInteractiveCard(
                                shape = androidx.compose.foundation.shape.CircleShape,
                                variant = Ios27GlassVariant.Chrome,
                                palette = palette,
                                backdrop = null,
                                showFloatingCapsuleChrome = true,
                                onClick = { clicks++ },
                            ),
                    ) {
                        androidx.compose.material3.Text("省电胶囊")
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("省电胶囊").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)

        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle { isLight = false }
        repeat(4) { composeRule.mainClock.advanceTimeByFrame() }
        composeRule.onNodeWithText("省电胶囊").assertIsDisplayed().performTouchInput {
            down(center)
            up()
        }
        repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
        assertEquals(2, clicks)
    }

    @Test
    fun vitroPopoverOverlayHost_morphingMenuFromLargeOrb_rendersItemsAndClicks() {
        var visible by mutableStateOf(true)
        var picked by mutableStateOf(false)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val popoverHost = rememberVitroPopoverHostState()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
                LocalVitroPopoverHost provides popoverHost,
            ) {
                Box(modifier = Modifier.size(412.dp, 640.dp)) {
                    VitroPopoverOverlayHost(
                        hostState = popoverHost,
                        fallbackBackdrop = backdrop,
                    )
                    VitroGlassPopoverMenu(
                        visible = visible,
                        onDismiss = { visible = false },
                        anchorBoundsInRoot = Rect(320f, 540f, 390f, 610f),
                        palette = palette,
                        anchorIcon = Icons.Rounded.Add,
                        anchorIconSize = 23.dp,
                        anchorCornerDp = 29.dp,
                        width = 218.dp,
                        backdrop = backdrop,
                        items = listOf(
                            VitroGlassPopoverItem(
                                label = "导入本地书籍",
                                icon = Icons.Rounded.UploadFile,
                                onClick = { picked = true },
                            ),
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导入本地书籍").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(picked)
        assertFalse(visible)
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
    fun shelfScreen_nineGridPagination_alignsRow3WithReadingNow_flipsAndInterruptsSmoothly() {
        val base = sampleBooks().first()
        val books = (0..11).map { idx ->
            base.copy(
                id = "grid_$idx",
                title = "九宫格测试书_${idx.toString().padStart(2, '0')}",
                seriesOverride = "__ungrouped__",
                lastReadAtMillis = 500_000L - idx * 1000L,
                importedAtMillis = 400_000L - idx * 1000L,
                progress = 0.25,
            )
        }
        var showShelf by mutableStateOf(false)
        var boundsResolver: ((String) -> Rect?)? = null
        val sharedRecentBounds = mutableStateOf(Offset.Unspecified)
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
                LocalReadingNowRecentCoverBoundsPxState provides sharedRecentBounds,
            ) {
                Box(modifier = Modifier.size(412.dp, 900.dp)) {
                    if (!showShelf) {
                        ReadingNowScreen(
                            books = books,
                            todaySeconds = 420,
                            weekSeconds = 3000,
                            monthSeconds = 3600,
                            weekDailySeconds = listOf(0, 420, 0, 0, 0, 0, 0),
                            palette = palette,
                            onOpenBook = {},
                            onOpenShelf = {},
                            onOpenStats = {},
                            onToggleBrightness = {},
                        )
                    } else {
                        ShelfScreen(
                            books = books,
                            shelves = emptyList(),
                            palette = palette,
                            onOpenBook = {},
                            onImportFilesClick = {},
                            onImportFolderClick = {},
                            onDeleteBooks = {},
                            onMoveBooksToShelf = { _, _ -> },
                            onGroupSeries = { _, _ -> },
                            onRemoveFromSeries = {},
                            onUpdateBookMeta = { _, _, _ -> },
                            onAddShelf = {},
                            onDeleteShelf = {},
                            onRegisterBoundsResolver = { boundsResolver = it },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val recentBounds = sharedRecentBounds.value
        assertTrue("Expected ReadingNow recent cover bounds to be reported, got $recentBounds", recentBounds != Offset.Unspecified)

        showShelf = true
        composeRule.waitForIdle()

        // Page 1 shows first 9 books cleanly; book 10 sits on Page 2
        composeRule.onNodeWithText("九宫格测试书_00").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_06").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_08").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_09").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").assertIsDisplayed()

        // Row 3 uses generous high-density cover sizing and stays safely above the bottom chevron / Dock
        val row3CoverRect = boundsResolver?.invoke("grid_6")
        assertTrue("Expected Row 3 book cover bounds to be registered", row3CoverRect != null)
        val densityPx = composeRule.density.density
        assertTrue(
            "Expected generous Shelf cover width (>= 100dp), got ${row3CoverRect!!.width / densityPx}dp",
            row3CoverRect.width >= 100f * densityPx,
        )
        val chevronBounds = composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").fetchSemanticsNode().boundsInRoot
        val row3TitleBounds = composeRule.onNodeWithText("九宫格测试书_06").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected Row 3 title bottom (${row3TitleBounds.bottom}) to stay above bottom chevron top (${chevronBounds.top})",
            row3TitleBounds.bottom <= chevronBounds.top + 2f,
        )

        // Click bottom chevron to flip to Page 2
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_09").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_11").assertIsDisplayed()
        composeRule.onNodeWithText("九宫格测试书_00").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("返回书架第一页").assertIsDisplayed()

        // Mid-flip interruption back to Page 1 -> interrupt -> resume cleanly
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("返回书架第一页").performClick()
        composeRule.mainClock.advanceTimeBy(110L)
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").performClick()
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_09").assertIsDisplayed()

        // Vertical swipe downward inside grid flips cleanly back to Page 1
        val itemBounds = composeRule.onNodeWithText("九宫格测试书_09").getUnclippedBoundsInRoot()
        composeRule.onRoot().performTouchInput {
            val startPt = Offset(centerX, itemBounds.top.toPx())
            down(startPt)
            moveBy(Offset(0f, 180f))
            moveBy(Offset(0f, 180f))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("九宫格测试书_00").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("上翻查看更多书架书籍").assertIsDisplayed()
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
