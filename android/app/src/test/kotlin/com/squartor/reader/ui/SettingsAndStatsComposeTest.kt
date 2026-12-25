package com.squartor.reader.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.TabTransitionCoordinator
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageItem
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StatsEchoCoverFilter
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.GeminiCornerGlowBrushCache
import com.squartor.reader.ui.glass.LocalAmbientGlowColors
import com.squartor.reader.ui.glass.LocalAmbientGlowColorsState
import com.squartor.reader.ui.glass.LocalPagerTransitioning
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.reader.ComposedPage
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.ReaderScreen
import com.squartor.reader.ui.screens.SettingsScreen
import com.squartor.reader.ui.screens.StatsGranularity
import com.squartor.reader.ui.screens.StatsScreen
import com.squartor.reader.ui.screens.UncroppedPosterCanvasLayout
import com.squartor.reader.ui.screens.UncroppedPosterInput
import com.squartor.reader.ui.screens.buildStatsEchoFilterSpec
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h900dp")
class SettingsAndStatsComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsScreen_streamlinedRootAndAppearanceThemeColorSources() {
        var currentStyle by mutableStateOf(
            ReadingStyle(themeColorSource = ThemeColorSource.bookCover),
        )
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
                        storageStats = StorageStats(
                            booksBytes = 12L * 1024L * 1024L,
                            cacheBytes = 2L * 1024L * 1024L,
                            bookFilesBytes = 12L * 1024L * 1024L,
                            coversAndFontsBytes = 3L * 1024L * 1024L,
                            tempAndRenderCacheBytes = 2L * 1024L * 1024L,
                            metadataBytes = 512L * 1024L,
                        ),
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

        // Option-A Settings root: pure canvas + 3 borderless tonal groups (阅读与体验 / 数据 / 应用).
        composeRule.onAllNodesWithText("外观模式").assertCountEquals(0)
        composeRule.onAllNodesWithText("导入书籍").assertCountEquals(0)
        composeRule.onAllNodesWithText("扫描文件夹").assertCountEquals(0)
        composeRule.onAllNodesWithText("定时切换").assertCountEquals(0)
        composeRule.onAllNodesWithText("字体与字重").assertCountEquals(0)
        composeRule.onAllNodesWithText("排版与翻页").assertCountEquals(0)
        composeRule.onAllNodesWithText("氛围光配色来源").assertCountEquals(0)
        composeRule.onAllNodesWithText("同步进度与书签至个人网盘").assertCountEquals(0)
        composeRule.onAllNodesWithText("记录阅读时长统计").assertCountEquals(0)
        composeRule.onNodeWithText("关于 SQuartor").assertIsDisplayed()
        composeRule.onNodeWithText("存储空间").assertIsDisplayed()
        composeRule.onNodeWithText("云同步").assertIsDisplayed()
        composeRule.onAllNodesWithText("听书与语音").assertCountEquals(0)
        composeRule.onNodeWithText("扩展与书源").assertIsDisplayed()

        composeRule.onNodeWithText("外观与材质").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        // Unified inset-grouped Appearance subpage: Hero day/night preview + Display & Theme + Material & Optics + Navigation (Predictive Back).
        assertEquals(com.squartor.reader.model.ReaderBackgroundId.green, ReadingStyle().readerBackground)
        composeRule.onAllNodesWithText("1:1 实时预览").assertCountEquals(0)
        composeRule.onAllNodesWithText("按住对比").assertCountEquals(0)
        composeRule.onAllNodesWithText("拖动体验折射").assertCountEquals(0)
        composeRule.onAllNodesWithText("欢迎来到 SQuartor").assertCountEquals(0)
        composeRule.onNodeWithText("在读").assertIsDisplayed()
        composeRule.onNodeWithText("显示与配色").assertIsDisplayed()
        composeRule.onNodeWithText("深浅模式").assertIsDisplayed()
        composeRule.onNodeWithText("全局主题色").assertIsDisplayed()
        composeRule.onNodeWithText("海报墙外围滤镜").assertIsDisplayed()
        composeRule.onAllNodesWithText("材质与光学").assertCountEquals(0)
        composeRule.onAllNodesWithText("界面材质").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("模糊与通透").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("通透").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("柔和").assertIsDisplayed()
        composeRule.onAllNodesWithText("导航").assertCountEquals(0)
        composeRule.onAllNodesWithText("预测性返回手势").assertCountEquals(0)
        composeRule.onAllNodesWithText("预测返回幅度").assertCountEquals(0)
        composeRule.onAllNodesWithText("折射度").assertCountEquals(0)
        composeRule.onAllNodesWithText("外观策略").assertCountEquals(0)

        // Theme color source picker popover
        composeRule.onNodeWithText("全局主题色").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("系统壁纸").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        assertEquals(ThemeColorSource.wallpaper, currentStyle.themeColorSource)

        composeRule.onNodeWithText("全局主题色").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("自定义").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        assertEquals(ThemeColorSource.custom, currentStyle.themeColorSource)

        // Batch 36: waterfall filter & light curtain selectors moved into Tab 0 top-left capsule and removed from Settings.
        composeRule.onAllNodesWithText("浅色在读瀑布流滤镜").assertCountEquals(0)
        composeRule.onAllNodesWithText("浅色过渡光幕样式").assertCountEquals(0)
    }

    @Test
    fun settingsScreen_storageSubPageDisplaysFourCategoriesAndModeSelector() {
        var currentStyle by mutableStateOf(
            ReadingStyle(defaultBookStorageMode = BookStorageMode.LINKED_URI),
        )
        var clearedCache = false
        var reclaimedCopies = false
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
                        storageStats = StorageStats(
                            booksBytes = 20L * 1024L * 1024L,
                            cacheBytes = 4L * 1024L * 1024L,
                            bookFilesBytes = 20L * 1024L * 1024L,
                            coversAndFontsBytes = 5L * 1024L * 1024L,
                            tempAndRenderCacheBytes = 4L * 1024L * 1024L,
                            metadataBytes = 1L * 1024L * 1024L,
                            topLargestBooks = listOf(
                                BookStorageItem(
                                    bookId = "b1",
                                    title = "银河铁道之夜",
                                    bytes = 12L * 1024L * 1024L,
                                    storageMode = BookStorageMode.MANAGED_COPY,
                                ),
                            ),
                        ),
                        palette = palette,
                        onUpdateStyle = { currentStyle = it },
                        onToggleBrightness = {},
                        onImportFontClick = {},
                        onDeleteFont = {},
                        onUpdateCloudSync = {},
                        onSyncUpload = {},
                        onSyncDownload = {},
                        onClearCache = { clearedCache = true },
                        onReclaimRedundantCopies = { reclaimedCopies = true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("存储空间").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("已使用", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("书籍原文件").assertIsDisplayed()
        composeRule.onNodeWithText("封面与字体").assertIsDisplayed()
        composeRule.onNodeWithText("临时与渲染缓存").assertIsDisplayed()
        composeRule.onNodeWithText("应用数据").assertIsDisplayed()
        // Tapping a category legend row highlights it in sync with the segmented capacity bar, tapping again clears
        composeRule.onNodeWithText("书籍原文件").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("书籍原文件").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("默认导入方式").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("托管副本").onLast().performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        assertEquals(BookStorageMode.MANAGED_COPY, currentStyle.defaultBookStorageMode)

        composeRule.onNodeWithText("释放应用内书籍").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("清理缓存").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("确认清理缓存？").assertIsDisplayed()
        composeRule.onNodeWithText("确认清理").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        assertTrue(clearedCache)
    }

    @Test
    fun storageSubPage_hidesZeroByteOnlineBooksAndReleaseActionWhenNoLocalCopiesExist() {
        val currentStyle = ReadingStyle(defaultBookStorageMode = BookStorageMode.LINKED_URI)
        val onlineBooks = listOf(
            BookEntry(
                id = "web1",
                title = "在线漫画测试作品",
                author = "测试作者",
                format = BookFormat.webComic,
                bookDir = "",
                sourcePath = "",
                importedAtMillis = 1000L,
                chapters = emptyList(),
                storageMode = BookStorageMode.MANAGED_COPY,
                fileSizeBytes = 0L,
            ),
            BookEntry(
                id = "web2",
                title = "在线轻小说测试作品",
                author = "测试作者",
                format = BookFormat.webNovel,
                bookDir = "",
                sourcePath = "",
                importedAtMillis = 1000L,
                chapters = emptyList(),
                storageMode = BookStorageMode.MANAGED_COPY,
                fileSizeBytes = 0L,
            ),
        )
        val palette = buildPaletteFromSeed(
            seed = Color(0xFF5863A8),
            isLight = true,
            label = "Test",
            id = AppThemeId.blue,
        )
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
                        books = onlineBooks,
                        storageStats = StorageStats(
                            booksBytes = 9L * 1024L * 1024L,
                            cacheBytes = 381L * 1024L * 1024L,
                            bookFilesBytes = 0L,
                            coversAndFontsBytes = 9L * 1024L * 1024L,
                            tempAndRenderCacheBytes = 381L * 1024L * 1024L,
                            metadataBytes = 31L * 1024L * 1024L,
                        ),
                        palette = palette,
                        onUpdateStyle = {},
                        onToggleBrightness = {},
                        onImportFontClick = {},
                        onDeleteFont = {},
                        onUpdateCloudSync = {},
                        onSyncUpload = {},
                        onSyncDownload = {},
                        onClearCache = {},
                        onReclaimRedundantCopies = {},
                    )
                }
            }
        }
        composeRule.onNodeWithText("存储空间").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("临时与渲染缓存").assertIsDisplayed()
        composeRule.onNodeWithText("应用数据").assertIsDisplayed()
        composeRule.onNodeWithText("封面与字体").assertIsDisplayed()
        composeRule.onNodeWithText("导入策略").assertIsDisplayed()
        composeRule.onNodeWithText("空间清理").assertIsDisplayed()
        composeRule.onAllNodesWithText("书籍原文件").assertCountEquals(0)
        composeRule.onAllNodesWithText("释放应用内书籍").assertCountEquals(0)
        composeRule.onAllNodesWithText("在线漫画测试作品").assertCountEquals(0)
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

        // Calm cream-white + slate-navy cover with ~2.5% neon-magenta title text:
        // tiny neon title strokes must NOT hijack primary seed into garish magenta.
        val calmWhiteCover = Bitmap.createBitmap(48, 68, Bitmap.Config.ARGB_8888)
        for (y in 0 until 68) {
            for (x in 0 until 48) {
                val color = when {
                    x in 43..45 && y in 6..28 -> AndroidColor.rgb(228, 32, 128) // ~2.1% neon magenta title ink
                    x in 12..34 && y in 26..58 -> AndroidColor.rgb(58, 72, 92)  // calm slate-navy uniform
                    else -> AndroidColor.rgb(248, 245, 240)                     // clean cream paper
                }
                calmWhiteCover.setPixel(x, y, color)
            }
        }
        try {
            val (primary, _) = requireNotNull(CoverAssetCache.extractVibrantColorPair(calmWhiteCover))
            val hsv = FloatArray(3)
            AndroidColor.RGBToHSV(
                (primary.red * 255).toInt(),
                (primary.green * 255).toInt(),
                (primary.blue * 255).toInt(),
                hsv,
            )
            assertFalse(
                "Tiny neon magenta title ink must not hijack calm cover, got $primary (H=${hsv[0]}, S=${hsv[1]})",
                (hsv[0] >= 300f || hsv[0] <= 20f) && hsv[1] > 0.30f,
            )
        } finally {
            calmWhiteCover.recycle()
        }

        // 4. Dark-stage cover with outer neon-yellow title border + centered sakura-pink protagonist
        // (e.g. Bocchi the Rock Vol.1): must prefer centered sakura pink over outer neon-yellow lettering.
        val darkStagePinkCover = Bitmap.createBitmap(48, 68, Bitmap.Config.ARGB_8888)
        for (y in 0 until 68) {
            for (x in 0 until 48) {
                val color = when {
                    x < 7 || (y < 6 && x > 22) -> AndroidColor.rgb(235, 224, 34) // outer yellow title spine
                    x in 16..31 && y in 14..38 -> AndroidColor.rgb(232, 146, 168) // centered sakura-pink hair/hoodie
                    else -> AndroidColor.rgb(20, 18, 22) // dark stage backdrop
                }
                darkStagePinkCover.setPixel(x, y, color)
            }
        }
        try {
            val (primary, _) = requireNotNull(CoverAssetCache.extractVibrantColorPair(darkStagePinkCover))
            assertTrue(
                "Expected centered sakura pink primary over dark-stage border yellow title, got $primary",
                primary.red > primary.green * 1.15f && primary.blue > primary.green * 1.02f,
            )
        } finally {
            darkStagePinkCover.recycle()
        }

        // 5. Pure B&W monochrome manga cover with ~1.5% warm reddish JPEG compression artifacts:
        // must stay true neutral achromatic graphite (NEVER amplify compression noise into pink!).
        val monochromeBwCover = Bitmap.createBitmap(48, 68, Bitmap.Config.ARGB_8888)
        for (y in 0 until 68) {
            for (x in 0 until 48) {
                val color = when {
                    x in 2..6 && y in 2..9 -> AndroidColor.rgb(122, 114, 115) // tiny warm JPEG dust
                    (x + y) % 2 == 0 -> AndroidColor.rgb(64, 64, 64)
                    else -> AndroidColor.rgb(148, 148, 148)
                }
                monochromeBwCover.setPixel(x, y, color)
            }
        }
        try {
            val (primary, _) = requireNotNull(CoverAssetCache.extractVibrantColorPair(monochromeBwCover))
            val maxCh = maxOf(primary.red, primary.green, primary.blue)
            val minCh = minOf(primary.red, primary.green, primary.blue)
            assertTrue(
                "Monochrome B&W cover must stay neutral graphite without pink tint, got $primary",
                (maxCh - minCh) < 0.08f,
            )
        } finally {
            monochromeBwCover.recycle()
        }

        // 6. Bright sunlit yellow comic cover (yellow backdrop + blonde hair in core + dark navy uniform + skin + white):
        // must extract clean sunlit yellow primary (NOT fall back to dark navy uniform) while Bocchi's dark-stage
        // outer yellow border still stayed sakura pink in case #4 above.
        val sunlitYellowCover = Bitmap.createBitmap(48, 68, Bitmap.Config.ARGB_8888)
        for (y in 0 until 68) {
            for (x in 0 until 48) {
                val color = when {
                    x in 12..34 && y in 34..60 -> AndroidColor.rgb(48, 56, 74)    // dark navy school uniform (~20%)
                    x in 16..32 && y in 20..33 -> AndroidColor.rgb(246, 214, 194) // character skin (~7%)
                    x in 12..24 && y in 8..22 -> AndroidColor.rgb(242, 202, 78)   // blonde/gold hair in core (~6%)
                    x in 28..45 && y in 4..24 -> AndroidColor.rgb(252, 250, 248)  // white speech/title panel (~11%)
                    else -> AndroidColor.rgb(246, 224, 48)                        // bright sunlit yellow cover backdrop (~56%)
                }
                sunlitYellowCover.setPixel(x, y, color)
            }
        }
        try {
            val (primary, _) = requireNotNull(CoverAssetCache.extractVibrantColorPair(sunlitYellowCover))
            assertTrue(
                "Expected sunlit yellow primary over dark navy uniform, got $primary",
                primary.red > 0.78f && primary.green > 0.65f && primary.blue < 0.45f,
            )
        } finally {
            sunlitYellowCover.recycle()
        }
    }

    @Test
    fun lightWaterfallTransitionStyle_roundTripsJsonAndDefaultsToAuroraWave() {
        assertEquals(
            listOf(
                com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave,
                com.squartor.reader.model.LightWaterfallTransitionStyle.prismCloud,
            ),
            com.squartor.reader.model.LightWaterfallTransitionStyle.entries,
        )
        val defaultStyle = ReadingStyle.fromJson(org.json.JSONObject())
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.duotone, defaultStyle.lightWaterfallFilter)
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.cinema, defaultStyle.darkWaterfallFilter)
        assertEquals(
            com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave,
            defaultStyle.lightWaterfallTransitionStyle,
        )
        assertEquals(
            com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave,
            defaultStyle.darkWaterfallTransitionStyle,
        )
        // Legacy removed transition styles fall back gracefully to auroraWave
        val legacyJson = org.json.JSONObject()
            .put("lightWaterfallTransitionStyle", "diagonalRays")
            .put("darkWaterfallTransitionStyle", "smoothDissolve")
        val legacyDecoded = ReadingStyle.fromJson(legacyJson)
        assertEquals(
            com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave,
            legacyDecoded.lightWaterfallTransitionStyle,
        )
        assertEquals(
            com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave,
            legacyDecoded.darkWaterfallTransitionStyle,
        )
        // Independent Light vs Dark persistence & helper routing (Light: duotone/tritone/halftone; Dark: cinema/obsidianSkylight/split/halftone)
        assertEquals(
            listOf(
                com.squartor.reader.model.LightWaterfallFilter.duotone,
                com.squartor.reader.model.LightWaterfallFilter.tritone,
                com.squartor.reader.model.LightWaterfallFilter.halftone,
            ),
            com.squartor.reader.model.LightWaterfallFilter.entriesFor(isLight = true),
        )
        assertEquals(
            listOf(
                com.squartor.reader.model.LightWaterfallFilter.cinema,
                com.squartor.reader.model.LightWaterfallFilter.obsidianSkylight,
                com.squartor.reader.model.LightWaterfallFilter.split,
                com.squartor.reader.model.LightWaterfallFilter.halftone,
            ),
            com.squartor.reader.model.LightWaterfallFilter.entriesFor(isLight = false),
        )
        assertTrue(com.squartor.reader.model.LightWaterfallFilter.duotone.usesLightColorWashStage)
        assertTrue(com.squartor.reader.model.LightWaterfallFilter.tritone.usesLightColorWashStage)
        assertTrue(com.squartor.reader.model.LightWaterfallFilter.halftone.usesLightColorWashStage)
        assertFalse(com.squartor.reader.model.LightWaterfallFilter.split.usesLightColorWashStage)
        assertFalse(com.squartor.reader.model.LightWaterfallFilter.cinema.usesLightColorWashStage)
        val dualStyle = ReadingStyle()
            .withActiveWaterfallFilter(isLight = true, filter = com.squartor.reader.model.LightWaterfallFilter.halftone)
            .withActiveWaterfallTransitionStyle(isLight = true, transitionStyle = com.squartor.reader.model.LightWaterfallTransitionStyle.prismCloud)
            .withActiveWaterfallFilter(isLight = false, filter = com.squartor.reader.model.LightWaterfallFilter.halftone)
            .withActiveWaterfallTransitionStyle(isLight = false, transitionStyle = com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave)
        val decodedDual = ReadingStyle.fromJson(dualStyle.toJson())
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.halftone, decodedDual.activeWaterfallFilter(isLight = true))
        assertEquals(com.squartor.reader.model.LightWaterfallTransitionStyle.prismCloud, decodedDual.activeWaterfallTransitionStyle(isLight = true))
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.halftone, decodedDual.activeWaterfallFilter(isLight = false))
        assertEquals(com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave, decodedDual.activeWaterfallTransitionStyle(isLight = false))

        // Legacy removed Light filters (tinted / split / cinema) migrate gracefully to duotone in Light Mode; Dark tinted migrates to split
        val migratedLegacyTinted = ReadingStyle.fromJson(
            org.json.JSONObject()
                .put("lightWaterfallFilter", "tinted")
                .put("darkWaterfallFilter", "tinted"),
        )
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.duotone, migratedLegacyTinted.activeWaterfallFilter(isLight = true))
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.split, migratedLegacyTinted.activeWaterfallFilter(isLight = false))
        val migratedLegacyLightSplit = ReadingStyle.fromJson(
            org.json.JSONObject()
                .put("lightWaterfallFilter", "split")
                .put("darkWaterfallFilter", "obsidianSkylight"),
        )
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.duotone, migratedLegacyLightSplit.activeWaterfallFilter(isLight = true))
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.obsidianSkylight, migratedLegacyLightSplit.activeWaterfallFilter(isLight = false))

        // Legacy dark duotone/tritone/experimental filters migrate safely to cinema
        val migratedLegacyDark = ReadingStyle.fromJson(
            org.json.JSONObject()
                .put("lightWaterfallFilter", "duotone")
                .put("darkWaterfallFilter", "tritone"),
        )
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.duotone, migratedLegacyDark.activeWaterfallFilter(isLight = true))
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.cinema, migratedLegacyDark.activeWaterfallFilter(isLight = false))
        val migratedFilmstrip = ReadingStyle.fromJson(
            org.json.JSONObject().put("darkWaterfallFilter", "filmstrip"),
        )
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.cinema, migratedFilmstrip.activeWaterfallFilter(isLight = false))

        // Verify adaptive Dock veil continuity across full [0f..1f] luminance range (zero step cliff at 0.48f!)
        for (appIsLight in listOf(false, true)) {
            var prevAlpha = -1f
            for (step in 0..100) {
                val lum = step / 100f
                val veil = com.squartor.reader.ui.glass.resolveAdaptiveDockVeilColor(
                    appIsLight = appIsLight,
                    blurLevel = 0.5f,
                    darkFrac = 1f,
                    luminance = lum,
                )
                if (prevAlpha >= 0f) {
                    val delta = kotlin.math.abs(veil.alpha - prevAlpha)
                    assertTrue(
                        "Dock adaptive veil alpha must be smooth without step jumps (appIsLight=$appIsLight, lum=$lum, delta=$delta)",
                        delta < 0.03f,
                    )
                }
                prevAlpha = veil.alpha
            }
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
    fun readerScreen_placesTwoRowAppleMusicDockWithLeftTocRightAaAndBottomChapterStrip() {
        val sampleBook = sampleBooks().first().copy(
            chapters = listOf(ReaderChapter(title = "第一章 起航", href = "ch1.xhtml", filePath = "")),
        )
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = darkAppPalettes[AppThemeId.blue]!!
        composeRule.setContent {
            CompositionLocalProvider(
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
        val aaBounds = composeRule.onNodeWithContentDescription("阅读排版与设置").fetchSemanticsNode().boundsInRoot
        val chapterBounds = composeRule.onNodeWithText("第一章 起航").fetchSemanticsNode().boundsInRoot
        val midX = rootBounds.center.x

        assertTrue("Expected TOC orb ($tocBounds) left of midX ($midX)", tocBounds.center.x < midX)
        assertTrue("Expected Aa orb ($aaBounds) right of midX ($midX)", aaBounds.center.x > midX)
        assertTrue(
            "Expected slim chapter strip ($chapterBounds) below Row 1 ($tocBounds, $aaBounds)",
            chapterBounds.center.y > tocBounds.center.y && chapterBounds.center.y > aaBounds.center.y,
        )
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

    @Test
    fun statsScreen_daySpineSingleScreenSupportsGranularityPeriodNavAndLensSwitch() {
        val today = LocalDate.now()
        val fmt = DateTimeFormatter.ISO_LOCAL_DATE
        val todayKey = today.format(fmt)
        val prevWeekKey = today.minusWeeks(1).format(fmt)

        val books = listOf(
            BookEntry(
                id = "spine-book-1",
                title = "人间失格",
                author = "太宰治",
                format = BookFormat.epub,
                bookDir = "/tmp/b1",
                sourcePath = "/tmp/b1.epub",
                importedAtMillis = 100L,
                chapters = listOf(ReaderChapter(title = "第一章", href = "c1", filePath = "c1")),
                progress = 0.45,
                lastReadAtMillis = 500L,
            ),
            BookEntry(
                id = "spine-book-2",
                title = "瓦尔登湖",
                author = "梭罗",
                format = BookFormat.epub,
                bookDir = "/tmp/b2",
                sourcePath = "/tmp/b2.epub",
                importedAtMillis = 200L,
                chapters = listOf(ReaderChapter(title = "第一章", href = "c1", filePath = "c1")),
                progress = 1.0,
                lastReadAtMillis = 400L,
            ),
        )
        val dailyTotals = mapOf(
            todayKey to 3600,
            prevWeekKey to 1200,
        )
        val bookStats = mapOf(
            "spine-book-1" to mapOf(todayKey to 2400, prevWeekKey to 1200),
            "spine-book-2" to mapOf(todayKey to 1200),
        )
        val palette = darkAppPalettes[AppThemeId.wine]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                ) {
                    StatsScreen(
                        books = books,
                        dailyTotals = dailyTotals,
                        bookStats = bookStats,
                        palette = palette,
                        onOpenBook = {},
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Option A single-screen Cover Time Frame: header + 周/月/年/全部 + 单本/系列 toggle + cover tiles
        composeRule.onNodeWithText("统计").assertIsDisplayed()
        composeRule.onNodeWithText("本周").assertIsDisplayed()
        composeRule.onNodeWithText("单本").assertIsDisplayed()

        // Switch granularity 周 -> 月 -> 年 -> 全部
        composeRule.onNodeWithText("月").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("本月").assertIsDisplayed()

        composeRule.onNodeWithText("年").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("今年").assertIsDisplayed()

        // Toggle 单本 -> 系列 while top header is visible
        composeRule.onNodeWithText("单本").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("系列").assertIsDisplayed()

        // Switching to 全部 enters pure showcase mode (top header hides, only mini-Dock remains)
        composeRule.onNodeWithText("全部").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("全部").assertCountEquals(1)
        composeRule.onAllNodesWithText("系列").assertCountEquals(0)

        // Step back to 周: top header returns cleanly as pure-display capsule (no expandable activity panel)
        composeRule.onNodeWithText("周").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("系列").assertIsDisplayed()
        composeRule.onNodeWithText("本周").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("展开阅读活跃与时间段").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("关闭活跃趋势").assertDoesNotExist()
    }

    @Test
    fun statsPosterWall_fitWidthRestingCameraSpansExactScreenWidthAcrossAllModes() {
        val vw = 1080f
        val vh = 2400f
        val topSafePx = 280f
        val opticalCenterY = 1140f

        // Test Week / Month / Year across single book, small clusters, large clusters, and 26-vol series drill-down
        for (tier in listOf(StatsGranularity.Week, StatsGranularity.Month, StatsGranularity.Year)) {
            for (count in listOf(1, 2, 3, 6, 12, 26)) {
                val includeZero = count == 26
                val inputs = (1..count).map { idx ->
                    val sec = if (includeZero && idx > 2) 0 else (5400 / idx).coerceAtLeast(30)
                    UncroppedPosterInput(
                        id = "b_$idx",
                        seconds = sec,
                        aspectRatio = if (idx % 2 == 0) 0.72f else 0.68f,
                    )
                }
                val layout = UncroppedPosterCanvasLayout.layout(
                    items = inputs,
                    granularity = tier,
                    viewportWidth = vw,
                    viewportHeight = vh,
                    includeZeroSecondItems = includeZero,
                )
                val cam = UncroppedPosterCanvasLayout.computeFitWidthRestingCamera(
                    layout = layout,
                    viewportWidth = vw,
                    viewportHeight = vh,
                    opticalCenterY = opticalCenterY,
                    topSafePx = topSafePx,
                )

                val coreLeft = layout.macroOriginX * cam.zoom + cam.panX
                val coreRight = (layout.macroOriginX + layout.macroWidth) * cam.zoom + cam.panX
                val coreWidth = coreRight - coreLeft
                assertEquals("Core left must sit flush at x=0 ($tier, n=$count)", 0f, coreLeft, 0.5f)
                assertEquals("Core right must sit flush at x=vw ($tier, n=$count)", vw, coreRight, 0.5f)
                assertEquals("Core width must span 100% screenWidth ($tier, n=$count)", vw, coreWidth, 0.5f)

                // Every core tile must remain strictly uncropped horizontally
                for (mt in layout.macroTiles) {
                    val tx0 = (layout.macroOriginX + mt.x) * cam.zoom + cam.panX
                    val tx1 = (layout.macroOriginX + mt.x + mt.width) * cam.zoom + cam.panX
                    assertTrue("Core tile ${mt.id} left=$tx0 must be >= -0.5 ($tier, n=$count)", tx0 >= -0.5f)
                    assertTrue("Core tile ${mt.id} right=$tx1 must be <= vw+0.5 ($tier, n=$count)", tx1 <= vw + 0.5f)
                }

                // Echo tiles seamlessly continue above/below when core height < screen height
                val coreScreenH = layout.macroHeight * cam.zoom
                val coreTop = layout.macroOriginY * cam.zoom + cam.panY
                val coreBottom = (layout.macroOriginY + layout.macroHeight) * cam.zoom + cam.panY
                if (coreScreenH <= vh) {
                    assertTrue("Core top=$coreTop should stay >= -0.5 ($tier, n=$count)", coreTop >= -0.5f)
                    assertTrue("Core bottom=$coreBottom should stay <= vh+0.5 ($tier, n=$count)", coreBottom <= vh + 0.5f)
                }
                val visible = UncroppedPosterCanvasLayout.visibleTilesAt(
                    result = layout,
                    panX = cam.panX / cam.zoom,
                    panY = cam.panY / cam.zoom,
                    viewportWidth = vw / cam.zoom,
                    viewportHeight = vh / cam.zoom,
                    marginPx = 64f / cam.zoom,
                )
                assertEquals("Unique core tiles must match input count ($tier, n=$count)", count, visible.count { !it.isEcho })
                assertTrue("Infinite mode must emit seamless echo tiles around core ($tier, n=$count)", visible.any { it.isEcho })
            }
        }

        // `All` mode stays identity 1.0x panoramic full-screen
        val allLayout = UncroppedPosterCanvasLayout.layout(
            items = listOf(UncroppedPosterInput("a1", 1200, 0.70f), UncroppedPosterInput("a2", 600, 0.70f)),
            granularity = StatsGranularity.All,
            viewportWidth = vw,
            viewportHeight = vh,
        )
        val allCam = UncroppedPosterCanvasLayout.computeFitWidthRestingCamera(allLayout, vw, vh)
        assertEquals(0f, allCam.panX, 0.001f)
        assertEquals(0f, allCam.panY, 0.001f)
        assertEquals(1f, allCam.zoom, 0.001f)
    }

    @Test
    fun statsEchoCoverFilter_serializesBackwardCompatiblyAndRendersInAppearanceSettings() {
        // 1. Default & backward-compatible JSON decoding
        val emptyDecoded = ReadingStyle.fromJson(org.json.JSONObject())
        assertEquals(StatsEchoCoverFilter.mangaBw, emptyDecoded.statsEchoCoverFilter)

        val unknownDecoded = ReadingStyle.fromJson(
            org.json.JSONObject().put("statsEchoCoverFilter", "legacyUnknownMode"),
        )
        assertEquals(StatsEchoCoverFilter.mangaBw, unknownDecoded.statsEchoCoverFilter)

        // Removed legacy echo filters ("softMist", "colorWash", "off") all fall back safely to mangaBw.
        for (legacy in listOf("softMist", "colorWash", "off")) {
            val decoded = ReadingStyle.fromJson(
                org.json.JSONObject().put("statsEchoCoverFilter", legacy),
            )
            assertEquals(StatsEchoCoverFilter.mangaBw, decoded.statsEchoCoverFilter)
        }
        // Removed legacy waterfall filter ("aurora") falls back to duotone (light) / cinema (dark).
        val legacyAuroraDecoded = ReadingStyle.fromJson(
            org.json.JSONObject()
                .put("lightWaterfallFilter", "aurora")
                .put("darkWaterfallFilter", "aurora"),
        )
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.duotone, legacyAuroraDecoded.lightWaterfallFilter)
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.cinema, legacyAuroraDecoded.darkWaterfallFilter)

        assertEquals(listOf(StatsEchoCoverFilter.mangaBw, StatsEchoCoverFilter.dimmed), StatsEchoCoverFilter.entries)
        for (filter in StatsEchoCoverFilter.entries) {
            val encoded = ReadingStyle(statsEchoCoverFilter = filter).toJson()
            val decoded = ReadingStyle.fromJson(encoded)
            assertEquals(filter, decoded.statsEchoCoverFilter)

            val spec = buildStatsEchoFilterSpec(filter, Color(0xFF2F6FA8), isDark = false)
            val darkSpec = buildStatsEchoFilterSpec(filter, Color(0xFF2F6FA8), isDark = true)
            assertNotNull("Expected non-null ColorFilter for $filter", spec.imageColorFilter)
            if (filter == StatsEchoCoverFilter.mangaBw) {
                // Photometrically locked: mangaBw fallback + baked plate share the single unified
                // `darkPlateDimAlpha` wash (0 separate fallback veil -> 0 color/brightness pop!).
                assertEquals(0f, spec.veilColor.alpha, 0.0001f)
                assertEquals(0f, darkSpec.veilColor.alpha, 0.0001f)
                assertEquals(0f, spec.darkPlateDimAlpha, 0.0001f)
                assertTrue("Expected unified dark dim wash for mangaBw", darkSpec.darkPlateDimAlpha > 0.25f)
            } else {
                assertTrue("Expected subtle translucent veil for $filter", spec.veilColor.alpha > 0.10f)
            }
            assertEquals(filter == StatsEchoCoverFilter.mangaBw, spec.isMangaInkStyle)
        }

        // 2. Settings -> 外观与材质 exposes the selector and updates ReadingStyle cleanly
        var currentStyle by mutableStateOf(ReadingStyle())
        val palette = darkAppPalettes[AppThemeId.blue]!!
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

        composeRule.onNodeWithText("外观与材质").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("海报墙外围滤镜").performScrollTo().assertIsDisplayed()

        fun pickEchoFilter(label: String) {
            composeRule.onNodeWithText("海报墙外围滤镜").performScrollTo().performClick()
            composeRule.mainClock.advanceTimeBy(300L)
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText(label).onLast().performClick()
            composeRule.mainClock.advanceTimeBy(300L)
            composeRule.waitForIdle()
        }

        pickEchoFilter("暗幕聚光")
        assertEquals(StatsEchoCoverFilter.dimmed, currentStyle.statsEchoCoverFilter)

        pickEchoFilter("漫画黑白")
        assertEquals(StatsEchoCoverFilter.mangaBw, currentStyle.statsEchoCoverFilter)

        // 3. Hex color parser handles #RRGGBB, RRGGBB, #RGB, and rejects malformed strings
        assertEquals(0xFFB00046.toInt(), com.squartor.reader.ui.screens.parseHexColorInput("#B00046"))
        assertEquals(0xFFB00046.toInt(), com.squartor.reader.ui.screens.parseHexColorInput("b00046"))
        assertEquals(0xFF33AAFF.toInt(), com.squartor.reader.ui.screens.parseHexColorInput("#3af"))
        assertEquals(null, com.squartor.reader.ui.screens.parseHexColorInput("#GGGGGG"))
        assertEquals(null, com.squartor.reader.ui.screens.parseHexColorInput("1234"))
    }

    @Test
    fun statsMangaHalftoneCache_bakesLuminanceModulated45DegPrintPlate() {
        val srcW = 120
        val srcH = 170
        val src = android.graphics.Bitmap.createBitmap(srcW, srcH, android.graphics.Bitmap.Config.ARGB_8888)
        val pixels = IntArray(srcW * srcH)
        for (y in 0 until srcH) {
            val v = when {
                y < srcH / 3 -> 28 // dark shadow band
                y < (srcH * 2) / 3 -> 132 // midtone halftone band
                else -> 236 // bright paper highlight band
            }
            val c = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            java.util.Arrays.fill(pixels, y * srcW, (y + 1) * srcW, c)
        }
        src.setPixels(pixels, 0, srcW, 0, 0, srcW, srcH)

        val baked = com.squartor.reader.ui.screens.StatsMangaHalftoneCache.bakeMangaHalftonePlate(src)
        assertNotNull("Expected baked 45-degree AM halftone print plate", baked)
        val plate = baked!!
        try {
            assertEquals(280, plate.width)
            assertTrue("Expected portrait aspect preserved: ${plate.height}", plate.height in 380..410)
            val out = IntArray(plate.width * plate.height)
            plate.getPixels(out, 0, plate.width, 0, 0, plate.width, plate.height)

            fun bandStats(yStart: Int, yEnd: Int): Pair<Double, Double> {
                var sum = 0.0
                var sumSq = 0.0
                var count = 0
                for (y in yStart until yEnd) {
                    val row = y * plate.width
                    for (x in 16 until (plate.width - 16)) {
                        val lum = (out[row + x] ushr 16) and 0xFF
                        sum += lum
                        sumSq += lum * lum
                        count++
                    }
                }
                val mean = sum / count
                val variance = (sumSq / count) - mean * mean
                return mean to variance
            }

            val (darkMean, _) = bandStats(24, plate.height / 3 - 24)
            val (midMean, midVar) = bandStats(plate.height / 3 + 24, (plate.height * 2) / 3 - 24)
            val (lightMean, _) = bandStats((plate.height * 2) / 3 + 24, plate.height - 24)

            assertTrue("Shadow mean ($darkMean) must be much darker than midtone ($midMean)", darkMean + 40.0 < midMean)
            assertTrue("Midtone mean ($midMean) must be darker than highlight ($lightMean)", midMean + 40.0 < lightMean)
            assertTrue("Midtone must contain real 45° AM halftone dot modulation (var=$midVar)", midVar > 180.0)
            assertTrue("Highlight paper should stay restrained below pure white ($lightMean)", lightMean in 180.0..228.0)

            // Verify native crisp thumbnail resolution is preserved (zero downscale mush!)
            val hdSrc = android.graphics.Bitmap.createBitmap(400, 560, android.graphics.Bitmap.Config.ARGB_8888)
            val hdPlate = com.squartor.reader.ui.screens.StatsMangaHalftoneCache.bakeMangaHalftonePlate(hdSrc)
            try {
                assertNotNull(hdPlate)
                assertEquals(400, hdPlate!!.width)
                assertEquals(560, hdPlate.height)
            } finally {
                hdPlate?.recycle()
                hdSrc.recycle()
            }
        } finally {
            plate.recycle()
            src.recycle()
        }
    }
}
