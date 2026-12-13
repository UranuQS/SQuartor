package com.squartor.reader.ui

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import org.robolectric.RuntimeEnvironment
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
import androidx.compose.ui.test.onLast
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
import com.squartor.reader.data.BookMangaDetector
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.BookStorageItem
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.model.StatsEchoCoverFilter
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.DockContextualAction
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
import com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost
import com.squartor.reader.ui.screens.ReadingNowScreen
import com.squartor.reader.ui.screens.SettingsScreen
import com.squartor.reader.ui.screens.ShelfScreen
import com.squartor.reader.ui.screens.StatsAdaptiveChromeHost
import com.squartor.reader.ui.screens.StatsAnnotationFilterKind
import com.squartor.reader.ui.screens.StatsAnnotationsWallContent
import com.squartor.reader.ui.screens.StatsGranularity
import com.squartor.reader.ui.screens.StatsScreen
import com.squartor.reader.ui.screens.StatsWallFace
import com.squartor.reader.ui.screens.UncroppedPosterCanvasLayout
import com.squartor.reader.ui.screens.UncroppedPosterInput
import com.squartor.reader.ui.screens.buildStatsEchoFilterSpec
import com.squartor.reader.ui.screens.computeStatsMiniDockRevealAlpha
import com.squartor.reader.ui.screens.computeStatsSlabEdgeGeometry
import com.squartor.reader.ui.screens.computeStatsWallFlipTransform
import com.squartor.reader.ui.screens.deriveHeroActionPalette
import com.squartor.reader.ui.screens.isLikelyMangaBookEntry
import com.squartor.reader.ui.screens.resolveStatsAnnotationTabSlideDirection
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
                    LocalPowerSaveMode provides true,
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

        // Streamlined Bento Settings root: Hero brand header + 6 rounded-square HyperOS cards (no legacy section headers).
        composeRule.onAllNodesWithText("外观模式").assertCountEquals(0)
        composeRule.onAllNodesWithText("导入书籍").assertCountEquals(0)
        composeRule.onAllNodesWithText("扫描文件夹").assertCountEquals(0)
        composeRule.onAllNodesWithText("定时切换").assertCountEquals(0)
        composeRule.onAllNodesWithText("字体与字重").assertCountEquals(0)
        composeRule.onAllNodesWithText("排版与翻页").assertCountEquals(0)
        composeRule.onAllNodesWithText("氛围光配色来源").assertCountEquals(0)
        composeRule.onAllNodesWithText("同步进度与书签至个人网盘").assertCountEquals(0)
        composeRule.onAllNodesWithText("记录阅读时长统计").assertCountEquals(0)
        composeRule.onNodeWithText("SQuartor").assertIsDisplayed()
        composeRule.onNodeWithText("存储空间").assertIsDisplayed()
        composeRule.onNodeWithText("WebDAV 同步").assertIsDisplayed()
        composeRule.onNodeWithText("听书与语音").assertIsDisplayed()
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
        composeRule.onNodeWithText("材质与光学").assertIsDisplayed()
        composeRule.onAllNodesWithText("界面材质").assertCountEquals(0)
        composeRule.onNodeWithText("模糊与通透").performScrollTo().assertIsDisplayed()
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
                    LocalPowerSaveMode provides true,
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
        // Tapping a category legend row highlights it in sync with the 3D cylinder, tapping again clears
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
        composeRule.waitForIdle()
        assertTrue(clearedCache)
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
        // Independent Light vs Dark persistence & helper routing (Dark excludes duotone/tritone cleanly)
        assertEquals(
            listOf(
                com.squartor.reader.model.LightWaterfallFilter.duotone,
                com.squartor.reader.model.LightWaterfallFilter.tritone,
                com.squartor.reader.model.LightWaterfallFilter.tinted,
                com.squartor.reader.model.LightWaterfallFilter.split,
                com.squartor.reader.model.LightWaterfallFilter.cinema,
            ),
            com.squartor.reader.model.LightWaterfallFilter.entriesFor(isLight = true),
        )
        assertEquals(
            listOf(
                com.squartor.reader.model.LightWaterfallFilter.cinema,
                com.squartor.reader.model.LightWaterfallFilter.split,
                com.squartor.reader.model.LightWaterfallFilter.tinted,
            ),
            com.squartor.reader.model.LightWaterfallFilter.entriesFor(isLight = false),
        )
        val dualStyle = ReadingStyle()
            .withActiveWaterfallFilter(isLight = true, filter = com.squartor.reader.model.LightWaterfallFilter.split)
            .withActiveWaterfallTransitionStyle(isLight = true, transitionStyle = com.squartor.reader.model.LightWaterfallTransitionStyle.prismCloud)
            .withActiveWaterfallFilter(isLight = false, filter = com.squartor.reader.model.LightWaterfallFilter.tinted)
            .withActiveWaterfallTransitionStyle(isLight = false, transitionStyle = com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave)
        val decodedDual = ReadingStyle.fromJson(dualStyle.toJson())
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.split, decodedDual.activeWaterfallFilter(isLight = true))
        assertEquals(com.squartor.reader.model.LightWaterfallTransitionStyle.prismCloud, decodedDual.activeWaterfallTransitionStyle(isLight = true))
        assertEquals(com.squartor.reader.model.LightWaterfallFilter.tinted, decodedDual.activeWaterfallFilter(isLight = false))
        assertEquals(com.squartor.reader.model.LightWaterfallTransitionStyle.auroraWave, decodedDual.activeWaterfallTransitionStyle(isLight = false))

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
                    LocalPowerSaveMode provides true,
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
        composeRule.onNodeWithText("按单本").assertIsDisplayed()

        // Switch granularity 周 -> 月 -> 年 -> 全部
        composeRule.onNodeWithText("月").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("本月").assertIsDisplayed()

        composeRule.onNodeWithText("年").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("今年").assertIsDisplayed()

        // Toggle 单本 -> 系列 while top header is visible
        composeRule.onNodeWithText("按单本").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("按系列").assertIsDisplayed()

        // Switching to 全部 enters pure showcase mode (top header hides, only mini-Dock remains)
        composeRule.onNodeWithText("全部").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("全部").assertCountEquals(1)
        composeRule.onAllNodesWithText("按系列").assertCountEquals(0)

        // Step back to 周: top header returns cleanly, open morphing left-capsule activity & period sheet, step to 上周, then dismiss
        composeRule.onNodeWithText("周").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("按系列").assertIsDisplayed()
        composeRule.onNodeWithText("本周").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("上一期").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("关闭活跃趋势").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("上周").assertIsDisplayed()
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

            val spec = buildStatsEchoFilterSpec(filter, Color(0xFF2F6FA8))
            assertNotNull("Expected non-null ColorFilter for $filter", spec.imageColorFilter)
            assertTrue("Expected subtle translucent veil for $filter", spec.veilColor.alpha > 0.10f)
            assertEquals(filter == StatsEchoCoverFilter.mangaBw, spec.isMangaInkStyle)
        }

        // 2. Settings -> 外观与材质 exposes the selector and updates ReadingStyle cleanly
        var currentStyle by mutableStateOf(ReadingStyle())
        val palette = darkAppPalettes[AppThemeId.blue]!!
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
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
    fun statsPureAllShowcaseAndMiniDockRevealAlpha_syncHostStateAndPreventMainDockGhosting() {
        // 1. Mini-Dock alpha reaches 0f BEFORE sliding behind Main Dock glass (<= 0.46f) and is 1f at rest
        assertEquals(1f, computeStatsMiniDockRevealAlpha(1.0f, isBehindMainDockSlot = true), 0.001f)
        assertEquals(0f, computeStatsMiniDockRevealAlpha(0.46f, isBehindMainDockSlot = true), 0.001f)
        assertEquals(0f, computeStatsMiniDockRevealAlpha(0.20f, isBehindMainDockSlot = true), 0.001f)
        assertEquals(0f, computeStatsMiniDockRevealAlpha(0.0f, isBehindMainDockSlot = true), 0.001f)
        val midAlpha = computeStatsMiniDockRevealAlpha(0.67f, isBehindMainDockSlot = true)
        assertTrue("Expected smooth mid-fade alpha in (0, 1), got $midAlpha", midAlpha in 0.25f..0.75f)

        // 2. StatsAdaptiveChromeHost.pureAllShowcaseModeState tracks visible + All granularity accurately
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val books = listOf(
            BookEntry(
                id = "all-mode-book",
                title = "银河铁道之夜",
                author = "宫泽贤治",
                format = BookFormat.epub,
                bookDir = "/tmp/all1",
                sourcePath = "/tmp/all1.epub",
                importedAtMillis = 100L,
                chapters = listOf(ReaderChapter(title = "第一章", href = "c1", filePath = "c1")),
                progress = 0.5,
                lastReadAtMillis = 500L,
            ),
        )
        val host = StatsAdaptiveChromeHost()
        val tabVisibleState = mutableStateOf(true)
        val palette = darkAppPalettes[AppThemeId.blue]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                    LocalStatsAdaptiveChromeHost provides host,
                ) {
                    StatsScreen(
                        books = books,
                        dailyTotals = mapOf(todayKey to 1800),
                        bookStats = mapOf("all-mode-book" to mapOf(todayKey to 1800)),
                        palette = palette,
                        onOpenBook = {},
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                        isVisibleState = tabVisibleState,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertFalse("Week mode must keep chrome visible", host.pureAllShowcaseModeState.value)

        // Switch to 全部 -> pure showcase activates
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()
        assertTrue("All mode on visible Stats tab must activate pure showcase", host.pureAllShowcaseModeState.value)

        // Leave Tab 2 -> resets to false immediately
        composeRule.runOnIdle { tabVisibleState.value = false }
        composeRule.waitForIdle()
        assertFalse("Leaving Stats tab must reset pureAllShowcaseModeState", host.pureAllShowcaseModeState.value)

        // Return to Tab 2 while still on 全部 -> re-activates
        composeRule.runOnIdle { tabVisibleState.value = true }
        composeRule.waitForIdle()
        assertTrue("Returning to Stats tab in All mode must re-activate pure showcase", host.pureAllShowcaseModeState.value)

        // Switch to 月 -> exits pure showcase smoothly
        composeRule.onNodeWithText("月").performClick()
        composeRule.waitForIdle()
        assertFalse("Switching away from All must exit pure showcase", host.pureAllShowcaseModeState.value)
    }

    @Test
    fun statsScreen_emptyPeriodShowsPoeticPromptAndResumeBookAction() {
        val sampleBook = BookEntry(
            id = "empty-resume-book",
            title = "银河铁道之夜",
            author = "宫泽贤治",
            format = BookFormat.epub,
            bookDir = "/tmp/g1",
            sourcePath = "/tmp/g1.epub",
            importedAtMillis = 300L,
            chapters = listOf(ReaderChapter(title = "第一章", href = "c1", filePath = "c1")),
            progress = 0.2,
            lastReadAtMillis = 600L,
        )
        var openedBookId: String? = null
        val palette = darkAppPalettes[AppThemeId.wine]!!

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides ReadingStyle(),
                    LocalVitroBackdrop provides backdrop,
                ) {
                    StatsScreen(
                        books = listOf(sampleBook),
                        dailyTotals = emptyMap(),
                        bookStats = emptyMap(),
                        palette = palette,
                        onOpenBook = { openedBookId = it.id },
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("这一期还没有阅读足迹").assertIsDisplayed()
        composeRule.onNodeWithText("继续阅读《银河铁道之夜》").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("empty-resume-book", openedBookId)
    }

    @Test
    fun statsDualWallFlip_transformsWithoutMirroring_andDisablesPureAllOnAnnotationsWall() {
        // 1. Pure 3D glossy card-flip math: clean swap at 90°, back face pre-rotated -180°, specular peak at midpoint
        val atFront = computeStatsWallFlipTransform(0f)
        assertFalse(atFront.showBackFace)
        assertEquals(0f, atFront.rotationYDeg, 0.001f)
        assertEquals(1f, atFront.scale, 0.001f)
        assertEquals(0f, atFront.specularAlpha, 0.001f)

        val midFront = computeStatsWallFlipTransform(0.25f)
        assertFalse(midFront.showBackFace)
        assertEquals(45f, midFront.rotationYDeg, 0.01f)
        assertTrue("Expected physical monolith lift scale in 0.87..0.96, got ${midFront.scale}", midFront.scale in 0.87f..0.96f)
        assertTrue(midFront.specularAlpha > 0.4f)

        val atEdge = computeStatsWallFlipTransform(0.5f)
        assertTrue(atEdge.showBackFace)
        assertEquals(-90f, atEdge.rotationYDeg, 0.01f)
        assertEquals(0.86f, atEdge.scale, 0.002f)
        assertEquals(1f, atEdge.specularAlpha, 0.001f)

        val atBack = computeStatsWallFlipTransform(1f)
        assertTrue(atBack.showBackFace)
        assertEquals(0f, atBack.rotationYDeg, 0.001f)
        assertEquals(1f, atBack.scale, 0.001f)
        assertEquals(0f, atBack.specularAlpha, 0.001f)

        // 2. Host toggleWallFace() + StatsScreen dual-wall wiring (Light Mode, All granularity)
        val nowMs = System.currentTimeMillis()
        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val book = BookEntry(
            id = "dual-wall-book",
            title = "银河铁道之夜",
            author = "宫泽贤治",
            format = BookFormat.epub,
            bookDir = "/tmp/dual_wall_book",
            sourcePath = "/tmp/dual_wall_book.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = listOf(
                ReaderChapter(title = "第一章 午后授课", href = "c1.xhtml", filePath = "c1.xhtml"),
                ReaderChapter(title = "第二章 银河车站", href = "c2.xhtml", filePath = "c2.xhtml"),
            ),
            progress = 0.5,
            lastReadAtMillis = nowMs,
            bookmarks = listOf(
                BookBookmark(
                    id = "bm_dual_1",
                    chapterIndex = 0,
                    page = 2,
                    pageCount = 10,
                    progress = 0.25,
                    createdAtMillis = nowMs - 3_600_000L,
                    snippet = "蓝色的银河在窗外流淌",
                ),
            ),
        )
        val annotations = mapOf(
            book.id to listOf(
                ReaderAnnotation(
                    id = "ann_dual_1",
                    bookId = book.id,
                    chapterIndex = 1,
                    startCharOffset = 88,
                    endCharOffset = 120,
                    quoteText = "银河车站的清晨静谧而明亮",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFFE8B04B.toInt(),
                    noteText = "最温柔的章节",
                    createdAtMillis = nowMs - 1_800_000L,
                ),
            ),
        )

        val host = StatsAdaptiveChromeHost()
        val tabVisibleState = mutableStateOf(true)
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var jumpedTarget: Triple<String, Int, Int>? = null

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    LocalVitroBackdrop provides backdrop,
                    LocalStatsAdaptiveChromeHost provides host,
                ) {
                    StatsScreen(
                        books = listOf(book),
                        dailyTotals = mapOf(todayKey to 2400),
                        bookStats = mapOf(book.id to mapOf(todayKey to 2400)),
                        palette = lightPalette,
                        onOpenBook = {},
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                        isVisibleState = tabVisibleState,
                        onOpenAnnotation = { b, ch, offset, _ ->
                            jumpedTarget = Triple(b.id, ch, offset)
                        },
                        annotationsByBook = annotations,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(StatsWallFace.PosterWall, host.wallFaceState.value)
        assertEquals(0, host.wallFlipTickState.intValue)

        // Switch to 全部 on PosterWall -> pureAllShowcaseModeState activates
        composeRule.onNodeWithText("全部").performClick()
        composeRule.waitForIdle()
        assertTrue("PosterWall + All must activate pure showcase", host.pureAllShowcaseModeState.value)

        // Flip to AnnotationsWall while STILL on 全部 -> pureAllShowcase MUST drop to false!
        composeRule.runOnIdle { host.toggleWallFace() }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        assertEquals(StatsWallFace.AnnotationsWall, host.wallFaceState.value)
        assertEquals(1, host.wallFlipTickState.intValue)
        assertFalse(
            "AnnotationsWall + All MUST keep pureAllShowcaseModeState == false so Top Chrome & Dock Orb stay visible",
            host.pureAllShowcaseModeState.value,
        )
        assertEquals(
            "AnnotationsWall must release forced dark status bar override in Light Mode",
            null,
            host.statusBarIsLightOverrideState.value,
        )
        assertEquals(
            "AnnotationsWall must release forced dark dock override in Light Mode",
            null,
            host.dockIsLightOverrideState.value,
        )
        assertEquals("2 条 · 1 本书", host.annotationsSummaryBadgeState.value)
        assertNotNull("AnnotationsWall must publish onExportAnnotationsMarkdown", host.onExportAnnotationsMarkdown)

        // Top KPI strip removed: counts live inline on hairline tabs while summary lives in top-left capsule
        composeRule.onAllNodesWithText("跨越 1 本书").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("书签").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("划线").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("想法").assertIsDisplayed()
        // KPI strip must NOT duplicate TopRight's "导出 MD" pill
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)
        composeRule.onNodeWithText("银河车站的清晨静谧而明亮").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(Triple(book.id, 1, 88), jumpedTarget)

        // Export action copies grouped Markdown cleanly to the system clipboard
        composeRule.runOnIdle { host.onExportAnnotationsMarkdown?.invoke() }
        composeRule.waitForIdle()
        val clipboard = RuntimeEnvironment.getApplication()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val exportedMd = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue("Expected Markdown header in clipboard, got: $exportedMd", exportedMd.contains("# Squartor 阅读标注与书签（全部）"))
        assertTrue("Expected highlight quote in exported Markdown", exportedMd.contains("银河车站的清晨静谧而明亮"))
        assertTrue("Expected note callout in exported Markdown", exportedMd.contains("最温柔的章节"))

        // Flip back to PosterWall -> pureAllShowcase restores cleanly on 全部
        composeRule.runOnIdle { host.toggleWallFace() }
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertEquals(StatsWallFace.PosterWall, host.wallFaceState.value)
        assertEquals(2, host.wallFlipTickState.intValue)
        assertTrue(
            "Returning to PosterWall while on All must restore pureAllShowcaseModeState",
            host.pureAllShowcaseModeState.value,
        )
    }

    @Test
    fun statsSlabEdgeGeometry_enforcesZeroIdleCostPeakThicknessAt90AndMonotonicLift() {
        val w = 1080f
        val h = 2400f
        val density = 3f

        // 1. At rest (0° and 180°): strictly zero flipping cost, zero thickness, zero corner clip, zero shadow
        val restFront = computeStatsSlabEdgeGeometry(w, h, density, flipProgress = 0f, isDark = true)
        assertFalse(restFront.isFlipping)
        assertFalse(restFront.showBackFace)
        assertEquals(0f, restFront.liftFraction, 0.0001f)
        assertEquals(1f, restFront.scale, 0.0001f)
        assertEquals(0f, restFront.cornerRadiusDp, 0.0001f)
        assertEquals(0f, restFront.slabThicknessDp, 0.0001f)
        assertEquals(0f, restFront.visibleEdgeWidthPx, 0.0001f)
        assertEquals(0f, restFront.shadowAlpha, 0.0001f)
        assertEquals(0f, restFront.shadowShiftXPx, 0.0001f)

        val restBack = computeStatsSlabEdgeGeometry(w, h, density, flipProgress = 1f, isDark = false)
        assertFalse(restBack.isFlipping)
        assertTrue(restBack.showBackFace)
        assertEquals(1f, restBack.scale, 0.0001f)
        assertEquals(0f, restBack.cornerRadiusDp, 0.0001f)
        assertEquals(0f, restBack.visibleEdgeWidthPx, 0.0001f)
        assertEquals(0f, restBack.shadowAlpha, 0.0001f)

        // 2. Continuous monotonic lift, thickness, corner rounding, and studio cast shadow from 0° -> 90°
        val samples = listOf(0.08f, 0.20f, 0.35f, 0.50f).map { p ->
            computeStatsSlabEdgeGeometry(w, h, density, flipProgress = p, isDark = true)
        }
        for (i in 0 until samples.lastIndex) {
            val a = samples[i]
            val b = samples[i + 1]
            assertTrue("Expected isFlipping=true for all mid-flip samples", a.isFlipping && b.isFlipping)
            assertTrue("Expected monotonic liftFraction: ${a.liftFraction} < ${b.liftFraction}", a.liftFraction < b.liftFraction)
            assertTrue("Expected monotonic scale dip: ${a.scale} > ${b.scale}", a.scale > b.scale)
            assertTrue("Expected monotonic cornerRadiusDp: ${a.cornerRadiusDp} < ${b.cornerRadiusDp}", a.cornerRadiusDp < b.cornerRadiusDp)
            assertTrue("Expected monotonic visibleEdgeWidthPx: ${a.visibleEdgeWidthPx} < ${b.visibleEdgeWidthPx}", a.visibleEdgeWidthPx < b.visibleEdgeWidthPx)
            assertTrue("Expected monotonic shadowShiftXPx: ${a.shadowShiftXPx} < ${b.shadowShiftXPx}", a.shadowShiftXPx < b.shadowShiftXPx)
            assertTrue("Expected monotonic shadowShiftYPx: ${a.shadowShiftYPx} < ${b.shadowShiftYPx}", a.shadowShiftYPx < b.shadowShiftYPx)
            assertTrue("Expected monotonic shadowAlpha: ${a.shadowAlpha} < ${b.shadowAlpha}", a.shadowAlpha < b.shadowAlpha)
        }

        // 3. Peak 90° edge-on monolith: bold >= 13.5dp physical thickness, 28dp rounded monolith corners, zero 1px collapse
        val peak = samples.last()
        assertTrue(peak.showBackFace)
        assertEquals(-90f, peak.rotationYDeg, 0.01f)
        assertEquals(0.86f, peak.scale, 0.002f)
        assertEquals(28f, peak.cornerRadiusDp, 0.01f)
        assertEquals(13.5f, peak.slabThicknessDp, 0.01f)
        assertTrue(
            "Expected peak 3D bezel width >= 13.5dp (${13.5f * density}px), got ${peak.visibleEdgeWidthPx}px",
            peak.visibleEdgeWidthPx >= 13.5f * density,
        )

        // 4. C0 continuity across the 90° swap boundary (89° vs 91°): edge stays dead-center with matching thickness
        val justBefore = computeStatsSlabEdgeGeometry(w, h, density, flipProgress = 0.495f, isDark = true)
        val justAfter = computeStatsSlabEdgeGeometry(w, h, density, flipProgress = 0.505f, isDark = true)
        assertFalse(justBefore.showBackFace)
        assertTrue(justAfter.showBackFace)
        assertEquals(justBefore.visibleEdgeWidthPx, justAfter.visibleEdgeWidthPx, 2.5f)
        val beforeMidX = (justBefore.edgeOuterX + justBefore.edgeInnerX) * 0.5f
        val afterMidX = (justAfter.edgeOuterX + justAfter.edgeInnerX) * 0.5f
        assertTrue(
            "Expected seamless edge center across 90° swap (before=$beforeMidX, after=$afterMidX)",
            kotlin.math.abs(beforeMidX - afterMidX) < 40f,
        )
    }

    @Test
    fun statsAnnotationsWall_directionalTabSwitch_noDuplicateExportButton_andMangaDetectorVetoesLightNovel() {
        // 1. Directional slide orientation matches tab ordinal progression
        assertEquals(1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.All, StatsAnnotationFilterKind.Bookmark))
        assertEquals(1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.Bookmark, StatsAnnotationFilterKind.Highlight))
        assertEquals(1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.Highlight, StatsAnnotationFilterKind.Note))
        assertEquals(-1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.Note, StatsAnnotationFilterKind.All))
        assertEquals(-1, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.Highlight, StatsAnnotationFilterKind.Bookmark))
        assertEquals(0, resolveStatsAnnotationTabSlideDirection(StatsAnnotationFilterKind.All, StatsAnnotationFilterKind.All))

        // 2. isLikelyMangaBookEntry delegates to BookMangaDetector and vetoes light novels with cover/color-illustration chapters
        val nowMs = System.currentTimeMillis()
        val lightNovelWithIllustrations = BookEntry(
            id = "ln-cover-illustrations",
            title = "魔女之旅 01",
            author = "白石定规",
            format = BookFormat.epub,
            bookDir = "/tmp/ln_illus",
            sourcePath = "/tmp/ln_illus.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = listOf(
                ReaderChapter(title = "001", href = "cover.xhtml", filePath = "cover.xhtml", wordCount = 0),
                ReaderChapter(title = "002", href = "color1.xhtml", filePath = "color1.xhtml", wordCount = 0),
                ReaderChapter(title = "003", href = "color2.xhtml", filePath = "color2.xhtml", wordCount = 0),
                ReaderChapter(title = "第一章 灰之魔女", href = "ch1.xhtml", filePath = "ch1.xhtml", wordCount = 4_200),
            ) + (4..19).map { idx ->
                ReaderChapter(
                    title = String.format(java.util.Locale.US, "%03d", idx),
                    href = "ch$idx.xhtml",
                    filePath = "ch$idx.xhtml",
                    wordCount = 3_100,
                )
            },
            wordCount = 54_000,
            pureTextCharCount = 56_000,
            bookmarks = listOf(
                BookBookmark(
                    id = "ln_bm_1",
                    chapterIndex = 3,
                    page = 2,
                    pageCount = 12,
                    progress = 0.25,
                    createdAtMillis = nowMs - 3_600_000L,
                    snippet = "星光书签摘录",
                ),
            ),
        )
        assertFalse(
            "Light novel with cover/illustration chapters must NEVER be classified as manga",
            isLikelyMangaBookEntry(lightNovelWithIllustrations),
        )
        assertEquals(
            BookMangaDetector.isMangaBook(lightNovelWithIllustrations),
            isLikelyMangaBookEntry(lightNovelWithIllustrations),
        )

        val legacyLightNovelNullPureChars = lightNovelWithIllustrations.copy(
            id = "ln-legacy-null-pure",
            wordCount = null,
            pureTextCharCount = null,
        )
        assertFalse(
            "Legacy-imported light novel with chapter wordCount > 500 must be vetoed as prose",
            isLikelyMangaBookEntry(legacyLightNovelNullPureChars),
        )

        val trueMangaBook = BookEntry(
            id = "true-manga-epub",
            title = "章魚嗶的原罪",
            author = "タイザン5",
            format = BookFormat.epub,
            bookDir = "/tmp/manga_true",
            sourcePath = "/tmp/manga_true.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = (1..24).map { idx ->
                ReaderChapter(
                    title = String.format(java.util.Locale.US, "第 %03d 頁", idx),
                    href = "p$idx.xhtml",
                    filePath = "p$idx.xhtml",
                    wordCount = 0,
                )
            },
            pureTextCharCount = 0,
        )
        assertTrue(
            "Per-page image manga EPUB must still be recognized as manga",
            isLikelyMangaBookEntry(trueMangaBook),
        )
        assertFalse(
            "TXT book must always be vetoed by BookMangaDetector",
            isLikelyMangaBookEntry(trueMangaBook.copy(format = BookFormat.txt)),
        )

        // 3. StatsAnnotationsWallContent switches 全部 -> 书签 -> 划线 -> 想法 cleanly with zero duplicate '导出 MD'
        val annotations = mapOf(
            lightNovelWithIllustrations.id to listOf(
                ReaderAnnotation(
                    id = "hl_only_1",
                    bookId = lightNovelWithIllustrations.id,
                    chapterIndex = 3,
                    startCharOffset = 20,
                    endCharOffset = 48,
                    quoteText = "纯划线句子摘录",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFFE8B04B.toInt(),
                    createdAtMillis = nowMs - 2_400_000L,
                ),
                ReaderAnnotation(
                    id = "note_1",
                    bookId = lightNovelWithIllustrations.id,
                    chapterIndex = 3,
                    startCharOffset = 90,
                    endCharOffset = 128,
                    quoteText = "带想法划线摘录",
                    style = AnnotationStyle.underline,
                    colorArgb = 0xFF6FA8DC.toInt(),
                    noteText = "这是一条深度思考",
                    createdAtMillis = nowMs - 1_200_000L,
                ),
            ),
        )
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var openedJump: Triple<String, Int, Int>? = null

        composeRule.setContent {
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                ) {
                    StatsAnnotationsWallContent(
                        books = listOf(lightNovelWithIllustrations),
                        annotationsByBook = annotations,
                        granularity = StatsGranularity.All,
                        periodLabel = "全部",
                        palette = lightPalette,
                        onOpenAnnotation = { b, ch, off, _ -> openedJump = Triple(b.id, ch, off) },
                        nowMillis = nowMs,
                        onExportAllMarkdown = { _, _ -> },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Zero '导出 MD' pill inside wall; UI exposes 3 tabs only (`书签 / 划线 / 想法`, no `全部`), defaulting to `划线`
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("全部").assertCountEquals(0)
        composeRule.onNodeWithText("全部颜色").assertIsDisplayed()
        composeRule.onNodeWithText("纯划线句子摘录").assertIsDisplayed()
        composeRule.onNodeWithText("带想法划线摘录").assertIsDisplayed()
        composeRule.onAllNodesWithText("星光书签摘录").assertCountEquals(0)

        // Switch to '书签' -> slides horizontally, hides color dots, renders bookmark card only
        composeRule.onNodeWithContentDescription("书签").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("全部颜色").assertCountEquals(0)
        composeRule.onNodeWithText("星光书签摘录").assertIsDisplayed()
        composeRule.onAllNodesWithText("纯划线句子摘录").assertCountEquals(0)
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)

        // Switch to '划线' -> shows color dots & both highlights (excluding pure bookmark)
        composeRule.onNodeWithContentDescription("划线").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("全部颜色").assertIsDisplayed()
        composeRule.onNodeWithText("纯划线句子摘录").assertIsDisplayed()
        composeRule.onNodeWithText("带想法划线摘录").assertIsDisplayed()
        composeRule.onAllNodesWithText("星光书签摘录").assertCountEquals(0)

        // Switch to '想法' -> keeps 5-color dot filter visible, shows note card only & tap jumps cleanly
        composeRule.onNodeWithContentDescription("想法").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("全部颜色").assertIsDisplayed()
        composeRule.onNodeWithText("这是一条深度思考").assertIsDisplayed()
        composeRule.onAllNodesWithText("纯划线句子摘录").assertCountEquals(0)
        composeRule.onNodeWithText("带想法划线摘录").performClick()
        composeRule.waitForIdle()
        assertEquals(Triple(lightNovelWithIllustrations.id, 3, 90), openedJump)
    }

    @Test
    fun statsAnnotationsWall_sortOrdersSearchFilterAndSharedTopChromeContract() {
        val nowMs = System.currentTimeMillis()
        val bookA = BookEntry(
            id = "sort-book-a",
            title = "A 银河铁道之夜",
            author = "宫泽贤治",
            format = BookFormat.epub,
            bookDir = "/tmp/sort_book_a",
            sourcePath = "/tmp/sort_book_a.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = listOf(ReaderChapter(title = "第一章 启程", href = "c1.xhtml", filePath = "c1.xhtml")),
        )
        val bookB = BookEntry(
            id = "sort-book-b",
            title = "B 魔女之旅",
            author = "白石定规",
            format = BookFormat.epub,
            bookDir = "/tmp/sort_book_b",
            sourcePath = "/tmp/sort_book_b.epub",
            importedAtMillis = nowMs - 86_400_000L,
            chapters = listOf(ReaderChapter(title = "第二章 灰之魔女", href = "c2.xhtml", filePath = "c2.xhtml")),
        )
        val anns = mapOf(
            bookA.id to listOf(
                ReaderAnnotation(
                    id = "a_older",
                    bookId = bookA.id,
                    chapterIndex = 0,
                    startCharOffset = 10,
                    endCharOffset = 30,
                    quoteText = "铁轨延伸向蓝色银河",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFFE8B04B.toInt(),
                    createdAtMillis = nowMs - 6_000_000L,
                ),
            ),
            bookB.id to listOf(
                ReaderAnnotation(
                    id = "b_newer",
                    bookId = bookB.id,
                    chapterIndex = 0,
                    startCharOffset = 20,
                    endCharOffset = 50,
                    quoteText = "旅途本身就是风景",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFF6FA8DC.toInt(),
                    noteText = "旅人独白",
                    createdAtMillis = nowMs - 1_000_000L,
                ),
            ),
        )

        // 1. Sort orders & fuzzy search query verification
        val newest = com.squartor.reader.ui.screens.aggregateLibraryAnnotations(
            books = listOf(bookA, bookB),
            granularity = StatsGranularity.All,
            nowMillis = nowMs,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = anns,
            sortOrder = com.squartor.reader.ui.screens.StatsAnnotationSortOrder.NewestFirst,
        )
        assertEquals(listOf("b_newer", "a_older"), newest.items.map { it.id })

        val oldest = com.squartor.reader.ui.screens.aggregateLibraryAnnotations(
            books = listOf(bookA, bookB),
            granularity = StatsGranularity.All,
            nowMillis = nowMs,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = anns,
            sortOrder = com.squartor.reader.ui.screens.StatsAnnotationSortOrder.OldestFirst,
        )
        assertEquals(listOf("a_older", "b_newer"), oldest.items.map { it.id })

        val byBook = com.squartor.reader.ui.screens.aggregateLibraryAnnotations(
            books = listOf(bookA, bookB),
            granularity = StatsGranularity.All,
            nowMillis = nowMs,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = anns,
            sortOrder = com.squartor.reader.ui.screens.StatsAnnotationSortOrder.ByBook,
        )
        assertEquals(listOf("a_older", "b_newer"), byBook.items.map { it.id })

        val searchedByNote = com.squartor.reader.ui.screens.aggregateLibraryAnnotations(
            books = listOf(bookA, bookB),
            granularity = StatsGranularity.All,
            nowMillis = nowMs,
            filterKind = StatsAnnotationFilterKind.Highlight,
            annotationsByBook = anns,
            searchQuery = "旅人独白",
        )
        assertEquals(listOf("b_newer"), searchedByNote.items.map { it.id })

        // 2. SharedTopChromeHost publishes 3-icon action capsule & secondary morph capsule slot
        val sharedHost = com.squartor.reader.SharedTopChromeHost()
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        composeRule.setContent {
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    com.squartor.reader.LocalSharedTopChromeHost provides sharedHost,
                ) {
                    StatsAnnotationsWallContent(
                        books = listOf(bookA, bookB),
                        annotationsByBook = anns,
                        granularity = StatsGranularity.All,
                        periodLabel = "全部",
                        palette = lightPalette,
                        onOpenAnnotation = { _, _, _, _ -> },
                        nowMillis = nowMs,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertTrue(sharedHost.tab2AnnotSecondaryBarVisible)
        assertNotNull(sharedHost.tab2AnnotSecondaryBarContent)
        assertEquals(
            listOf("annot_search", "annot_sort", "annot_books"),
            sharedHost.tab2AnnotationsActionItems.map { it.key },
        )
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)

        // Triggering search action expands the glass search bar cleanly
        composeRule.runOnIdle { sharedHost.tab2AnnotationsActionItems.first().onClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索摘录、想法、书名或章节…").assertIsDisplayed()
        composeRule.onNodeWithText("收起").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("搜索摘录、想法、书名或章节…").assertCountEquals(0)
    }

    @Test
    fun statsAnnotationsWall_emptyPeriodShowsSwitchToAllAndHidesBadgeWhenEmpty() {
        val nowMs = System.currentTimeMillis()
        val oldTimestampMs = nowMs - 45L * 86_400_000L
        val bookWithOldAnnotation = BookEntry(
            id = "old-ann-book",
            title = "星之声",
            author = "新海诚",
            format = BookFormat.epub,
            bookDir = "/tmp/old_ann_book",
            sourcePath = "/tmp/old_ann_book.epub",
            importedAtMillis = oldTimestampMs,
            chapters = listOf(
                ReaderChapter(title = "第一章 银河", href = "c1.xhtml", filePath = "c1.xhtml"),
            ),
            progress = 0.5,
            lastReadAtMillis = oldTimestampMs,
        )
        val oldAnnotations = mapOf(
            bookWithOldAnnotation.id to listOf(
                ReaderAnnotation(
                    id = "ann_old_1",
                    bookId = bookWithOldAnnotation.id,
                    chapterIndex = 0,
                    startCharOffset = 12,
                    endCharOffset = 36,
                    quoteText = "跨越光年的历史摘录",
                    style = AnnotationStyle.highlight,
                    colorArgb = 0xFFE8B04B.toInt(),
                    createdAtMillis = oldTimestampMs,
                ),
            ),
        )
        val host = StatsAdaptiveChromeHost().apply {
            wallFaceState.value = StatsWallFace.AnnotationsWall
            wallFlipProgressState.floatValue = 1f
        }
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var currentBooks by mutableStateOf(listOf(bookWithOldAnnotation))
        var currentAnnotations by mutableStateOf(oldAnnotations)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    LocalVitroBackdrop provides backdrop,
                    LocalStatsAdaptiveChromeHost provides host,
                ) {
                    StatsScreen(
                        books = currentBooks,
                        dailyTotals = emptyMap(),
                        bookStats = emptyMap(),
                        palette = lightPalette,
                        onOpenBook = {},
                        onOpenDetail = {},
                        sharedBackdrop = backdrop,
                        annotationsByBook = currentAnnotations,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Default Week is empty while All-time has data: badge must be empty and '查看全部时间 ›' must be shown
        assertEquals("", host.annotationsSummaryBadgeState.value)
        composeRule.onNodeWithText("“").assertIsDisplayed()
        composeRule.onNodeWithText("本周暂无标注").assertIsDisplayed()
        composeRule.onNodeWithText("查看全部时间 ›").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Clicking '查看全部时间 ›' switches granularity to All and reveals historical annotation + updates capsule badge
        composeRule.onNodeWithText("跨越光年的历史摘录").assertIsDisplayed()
        assertEquals("1 条 · 1 本书", host.annotationsSummaryBadgeState.value)

        // When all-time is also empty, '查看全部时间 ›' must not be shown
        composeRule.runOnIdle {
            currentBooks = emptyList()
            currentAnnotations = emptyMap()
        }
        composeRule.waitForIdle()
        assertEquals("", host.annotationsSummaryBadgeState.value)
        composeRule.onNodeWithText("还没有标注或书签").assertIsDisplayed()
        composeRule.onAllNodesWithText("查看全部时间 ›").assertCountEquals(0)
    }

    @Test
    fun settingsScreen_webDavNavigatesDirectlyToInlineSubPageAndShowsSyncScope() {
        val darkPalette = darkAppPalettes[AppThemeId.blue] ?: darkAppPalettes.values.first()
        var cloudSync by mutableStateOf(CloudSyncSettings())

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides ReadingStyle(appTheme = AppThemeId.blue),
                    LocalVitroBackdrop provides backdrop,
                ) {
                    SettingsScreen(
                        style = ReadingStyle(appTheme = AppThemeId.blue),
                        fonts = emptyList(),
                        cloudSync = cloudSync,
                        storageStats = StorageStats(booksBytes = 0L, cacheBytes = 0L),
                        palette = darkPalette,
                        onUpdateStyle = {},
                        onToggleBrightness = {},
                        onImportFontClick = {},
                        onDeleteFont = {},
                        onUpdateCloudSync = { cloudSync = it },
                        onSyncUpload = {},
                        onSyncDownload = {},
                        onClearCache = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // First tap on WebDAV 同步 navigates directly into CloudSyncSubPage (no home modal sheet)
        composeRule.onNodeWithText("WebDAV 同步").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("配置 WebDAV").assertCountEquals(0)
        composeRule.onNodeWithText("WebDAV 服务器").assertIsDisplayed()
        composeRule.onNodeWithText("保存并连接").assertIsDisplayed()
        composeRule.onNodeWithText("同步内容：阅读进度、书签、书架分类、阅读统计、应用设置、在线藏书、书源与 Cookie（不含本地书籍文件与批注）。")
            .assertIsDisplayed()
    }

    @Test
    fun appearanceSubPage_showsFourModeBrightnessCardAndScheduledHourSteppers() {
        val darkPalette = darkAppPalettes[AppThemeId.blue] ?: darkAppPalettes.values.first()
        var currentStyle by mutableStateOf(
            ReadingStyle(
                appTheme = AppThemeId.blue,
                brightnessMode = AppBrightnessMode.system,
                dayStartHour = 7,
                nightStartHour = 22,
            ),
        )

        // JSON serialize/deserialize round-trip for scheduled brightness mode + hours
        val roundTripped = ReadingStyle.fromJson(
            ReadingStyle(
                brightnessMode = AppBrightnessMode.scheduled,
                dayStartHour = 8,
                nightStartHour = 23,
            ).toJson(),
        )
        assertEquals(AppBrightnessMode.scheduled, roundTripped.brightnessMode)
        assertEquals(8, roundTripped.dayStartHour)
        assertEquals(23, roundTripped.nightStartHour)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides currentStyle,
                    LocalVitroBackdrop provides backdrop,
                ) {
                    SettingsScreen(
                        style = currentStyle,
                        fonts = emptyList(),
                        cloudSync = CloudSyncSettings(),
                        storageStats = StorageStats(booksBytes = 0L, cacheBytes = 0L),
                        palette = darkPalette,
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
        composeRule.waitForIdle()

        composeRule.onNodeWithText("外观与材质").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("深浅模式").assertIsDisplayed()
        composeRule.onNodeWithText("跟随系统").assertIsDisplayed()
        composeRule.onAllNodesWithText("白天开始").assertCountEquals(0)

        // Tap 深浅模式 -> select 定时切换 -> reveals 白天开始 & 夜间开始 hour steppers
        composeRule.onNodeWithText("深浅模式").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("定时切换").performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        assertEquals(AppBrightnessMode.scheduled, currentStyle.brightnessMode)
        composeRule.onNodeWithText("白天开始").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("夜间开始").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("07:00").assertIsDisplayed()
        composeRule.onNodeWithText("22:00").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("增加白天开始").performClick()
        composeRule.waitForIdle()
        assertEquals(8, currentStyle.dayStartHour)
        composeRule.onNodeWithText("08:00").assertIsDisplayed()
    }

    @Test
    fun resolveEffectiveStatusBarPolarity_switchesAtSlideMidpointAnd3DFlipCrossing() {
        // 1. Horizontal Tab 1 (Light Shelf) -> Tab 2 (Dark PosterWall): stays light at 0.47f, flips dark at 0.48f
        assertEquals(
            true to true,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 1,
                selectedTab = 2,
                isTransitioning = true,
                fromTab = 1,
                toTab = 2,
                transitionProgress = 0.47f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
                wallFlipProgress = 0f,
                statsStatusBarOverride = false,
                statsDockOverride = false,
                isMainOverlayClear = true,
            ),
        )
        assertEquals(
            false to false,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 1,
                selectedTab = 2,
                isTransitioning = true,
                fromTab = 1,
                toTab = 2,
                transitionProgress = 0.48f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
                wallFlipProgress = 0f,
                statsStatusBarOverride = false,
                statsDockOverride = false,
                isMainOverlayClear = true,
            ),
        )

        // 2. Horizontal Tab 0 (Light Wash white status icons) -> Tab 1 (Light Shelf dark status icons)
        assertEquals(
            false to true,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 0,
                selectedTab = 1,
                isTransitioning = true,
                fromTab = 0,
                toTab = 1,
                transitionProgress = 0.47f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
                wallFlipProgress = 0f,
                statsStatusBarOverride = null,
                statsDockOverride = null,
                isMainOverlayClear = true,
            ),
        )
        assertEquals(
            true to true,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 0,
                selectedTab = 1,
                isTransitioning = true,
                fromTab = 0,
                toTab = 1,
                transitionProgress = 0.48f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.PosterWall,
                wallFlipProgress = 0f,
                statsStatusBarOverride = null,
                statsDockOverride = null,
                isMainOverlayClear = true,
            ),
        )

        // 3. Tab 2 3D wall flip (PosterWall -> AnnotationsWall): flips cleanly at exact 90° crossing (0.50f)
        assertEquals(
            false to false,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 2,
                selectedTab = 2,
                isTransitioning = false,
                fromTab = -1,
                toTab = -1,
                transitionProgress = 1f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall,
                wallFlipProgress = 0.49f,
                statsStatusBarOverride = false,
                statsDockOverride = false,
                isMainOverlayClear = true,
            ),
        )
        assertEquals(
            true to true,
            com.squartor.reader.resolveEffectiveStatusBarPolarity(
                settledTab = 2,
                selectedTab = 2,
                isTransitioning = false,
                fromTab = -1,
                toTab = -1,
                transitionProgress = 1f,
                isLight = true,
                wallFace = com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall,
                wallFlipProgress = 0.50f,
                statsStatusBarOverride = false,
                statsDockOverride = false,
                isMainOverlayClear = true,
            ),
        )
    }

    @Test
    fun settingsSubPage_standardBack_preservesSliderAndDismissesCleanly() {
        var currentStyle by mutableStateOf(
            ReadingStyle(
                surfaceMaterialMode = com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                glassBlurLevel = 0.50f,
            ),
        )
        val darkPalette = darkAppPalettes[AppThemeId.blue] ?: darkAppPalettes.values.first()

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                CompositionLocalProvider(
                    LocalPowerSaveMode provides true,
                    LocalReadingStyle provides currentStyle,
                    LocalVitroBackdrop provides backdrop,
                ) {
                    SettingsScreen(
                        style = currentStyle,
                        fonts = emptyList(),
                        cloudSync = CloudSyncSettings(),
                        storageStats = StorageStats(booksBytes = 0L, cacheBytes = 0L),
                        palette = darkPalette,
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
        composeRule.waitForIdle()

        // 1. Open 外观与材质 subpage
        composeRule.onNodeWithText("外观与材质").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("深浅模式").assertIsDisplayed()

        // 2. Dragging the blur slider horizontally adjusts blur cleanly
        composeRule.onNodeWithContentDescription("模糊与通透").performScrollTo().performTouchInput {
            swipeRight(startX = width * 0.25f, endX = width * 0.85f, durationMillis = 220L)
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertTrue(
            "Expected blur slider drag to increase glassBlurLevel beyond 0.50f, got ${currentStyle.glassBlurLevel}",
            currentStyle.glassBlurLevel > 0.65f,
        )
        composeRule.onNodeWithText("深浅模式").assertExists()

        // 3. Back orb dismisses cleanly back to Settings Home
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("深浅模式").assertCountEquals(0)
        composeRule.onNodeWithText("外观与材质").assertIsDisplayed()
    }

    @Test
    fun aboutSubPage_rendersRasterAppIconWithoutAdaptiveIconCrash() {
        val palette = darkAppPalettes[AppThemeId.blue] ?: darkAppPalettes.values.first()
        composeRule.setContent {
            CompositionLocalProvider(
                LocalPowerSaveMode provides true,
                LocalReadingStyle provides ReadingStyle(),
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    com.squartor.reader.ui.screens.AboutSubPage(
                        palette = palette,
                        onBack = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SQuartor").assertIsDisplayed()
        composeRule.onNodeWithText("SQuartor Reader").assertDoesNotExist()
        composeRule.onNodeWithText("检查更新").assertIsDisplayed()
        composeRule.onNodeWithText("更新日志").assertIsDisplayed()
        composeRule.onNodeWithText("项目源码").assertIsDisplayed()
        composeRule.onNodeWithText("问题反馈").assertIsDisplayed()
        composeRule.onNodeWithText("日志与配置").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("引用库与开源许可").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("SQuartor 液态流光氛围").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("SQuartor 应用图标").assertIsDisplayed()
        composeRule.onNodeWithText("至今", substring = true).assertDoesNotExist()
    }

    @Test
    fun aboutSubPage_semanticVersionComparisonWorks() {
        assertTrue(com.squartor.reader.ui.screens.compareSemanticVersion("v1.2.0", "1.1.1") > 0)
        assertEquals(0, com.squartor.reader.ui.screens.compareSemanticVersion("v1.1.1", "1.1.1"))
        assertTrue(com.squartor.reader.ui.screens.compareSemanticVersion("1.1.0", "1.1.1") < 0)

        val assets = org.json.JSONArray()
            .put(org.json.JSONObject().put("name", "checksums.txt").put("browser_download_url", "https://example.com/a.txt").put("size", 1024))
            .put(org.json.JSONObject().put("name", "SQuartor-v1.1.3.apk").put("browser_download_url", "https://example.com/SQuartor-v1.1.3.apk").put("size", 30_303_846))
        val picked = com.squartor.reader.ui.screens.selectReleaseApkAsset(assets)
        assertNotNull(picked)
        assertEquals("SQuartor-v1.1.3.apk", picked!!.name)
        assertEquals("https://example.com/SQuartor-v1.1.3.apk", picked.downloadUrl)
        assertEquals("28.9 MB", com.squartor.reader.ui.screens.formatUpdateTransferSize(picked.sizeBytes))
        assertEquals("512 KB", com.squartor.reader.ui.screens.formatUpdateTransferSize(512L * 1024L))
    }

    @Test
    fun settingsFastPropertyMorphOverlay_mountsAndAnimatesWithoutCrash() {
        var showOverlay by mutableStateOf(false)
        var hideForPrep by mutableStateOf(true)
        val anim = androidx.compose.animation.core.Animatable(0f)
        composeRule.setContent {
            val l1 = androidx.compose.ui.graphics.rememberGraphicsLayer()
            val l2 = androidx.compose.ui.graphics.rememberGraphicsLayer()
            val l3 = androidx.compose.ui.graphics.rememberGraphicsLayer()
            Box(modifier = Modifier.size(412.dp, 880.dp)) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.fillMaxSize())
                        if (showOverlay) {
                            com.squartor.reader.ui.screens.SettingsFastPropertyMorphOverlay(
                                morphOrigin = Rect(20f, 300f, 400f, 520f),
                                pushPopAnim = anim,
                                isClosingProvider = { false },
                                hideForPrep = hideForPrep,
                                forcePreRaster = false,
                                cardOriginCornerPx = 60f,
                                screenCornerRadiusPx = 110f,
                                isLightPalette = true,
                                originCardShellLayer = l1,
                                isShellRecordedProvider = { false },
                                shellRecordedSizeProvider = { androidx.compose.ui.unit.IntSize(380, 220) },
                                subPageFrozenLayer = l2,
                                isSubPageRecordedProvider = { false },
                                originCardContentLayer = l3,
                                isContentRecordedProvider = { false },
                                contentRecordedSizeProvider = { androidx.compose.ui.unit.IntSize(380, 220) },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        showOverlay = true
        composeRule.waitForIdle()
        hideForPrep = false
        composeRule.waitForIdle()
        showOverlay = false
        composeRule.waitForIdle()
    }
}
