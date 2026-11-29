package com.squartor.reader.model

import android.app.Application
import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import com.squartor.reader.data.BookRepository
import com.squartor.reader.ui.state.AppViewModel
import org.json.JSONObject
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
class StyleModelsTest {

    @Test
    fun readingStyle_migratesLegacyClarityAndOpacityWhenNewKeysMissing() {
        val legacyClear = ReadingStyle.fromJson(
            JSONObject(mapOf("glassClarityMode" to "clear", "glassOpacityLevel" to 0.5)),
        )
        assertEquals(0.35f, legacyClear.glassBlurLevel, 0.0001f)
        assertEquals(0.5f, legacyClear.glassDistortionLevel, 0.0001f)

        val legacyTinted = ReadingStyle.fromJson(
            JSONObject(mapOf("glassClarityMode" to "tinted", "glassOpacityLevel" to 1.0)),
        )
        assertEquals(0.868f, legacyTinted.glassBlurLevel, 0.0001f)
    }

    @Test
    fun readingStyle_defaultsAndFontWeightClampingStayWithinBounds() {
        val defaults = ReadingStyle()
        assertEquals(0.5f, defaults.glassBlurLevel, 0.0001f)
        assertEquals(0.5f, defaults.glassDistortionLevel, 0.0001f)
        assertEquals(FontWeight(400), defaults.fontWeight)

        assertEquals(FontWeight(100), ReadingStyle(fontWeightValue = 10).fontWeight)
        assertEquals(FontWeight(900), ReadingStyle(fontWeightValue = 1200).fontWeight)
        assertEquals(FontWeight(600), ReadingStyle(fontWeightValue = 600).fontWeight)
    }

    @Test
    fun readingStyle_isScheduledLightHandlesStandardAndOvernightRanges() {
        val dayStyle = ReadingStyle(dayStartHour = 7, nightStartHour = 22)
        assertTrue(dayStyle.isScheduledLight(7))
        assertTrue(dayStyle.isScheduledLight(15))
        assertFalse(dayStyle.isScheduledLight(22))
        assertFalse(dayStyle.isScheduledLight(6))

        val wrapStyle = ReadingStyle(dayStartHour = 20, nightStartHour = 6)
        assertTrue(wrapStyle.isScheduledLight(21))
        assertTrue(wrapStyle.isScheduledLight(3))
        assertFalse(wrapStyle.isScheduledLight(6))
        assertFalse(wrapStyle.isScheduledLight(12))

        val equalStyle = ReadingStyle(dayStartHour = 8, nightStartHour = 8)
        assertTrue(equalStyle.isScheduledLight(0))
        assertTrue(equalStyle.isScheduledLight(14))
    }

    @Test
    fun readingStyle_toJsonAndFromJsonRoundTripsAllCustomFields() {
        val original = ReadingStyle(
            brightnessMode = AppBrightnessMode.dark,
            dayStartHour = 6,
            nightStartHour = 23,
            autoNightPaper = false,
            appTheme = AppThemeId.green,
            customThemeColorValue = 0xFF336699.toInt(),
            readerBackground = ReaderBackgroundId.green,
            fontSize = 22.5f,
            lineHeight = 2.0f,
            paragraphSpacing = 18f,
            letterSpacing = 0.8f,
            pageMargin = 32f,
            verticalMargin = 52f,
            readingFlow = ReadingFlowMode.scroll,
            reverseTapPageTurn = true,
            firstLineIndent = false,
            dimJapaneseText = false,
            pageTurnAnimation = true,
            fontWeightValue = 600,
            fontName = "SourceHanSerif",
            fontPath = "/books/fonts/serif.otf",
            appFontName = "NotoSansSC",
            appFontPath = "/books/fonts/ui.ttf",
            glassBlurLevel = 0.72f,
            glassDistortionLevel = 0.84f,
        )

        val restored = ReadingStyle.fromJson(original.toJson())
        assertEquals(original, restored)
    }

    @Test
    fun cloudSyncSettings_toJsonAndFromJsonHandlesNullAndTimestamps() {
        val withNulls = CloudSyncSettings(
            enabled = true,
            endpoint = "https://dav.example.com/squartor",
            username = "reader",
            password = "secret",
            lastUploadAtMillis = null,
            lastDownloadAtMillis = null,
        )
        val restoredNulls = CloudSyncSettings.fromJson(withNulls.toJson())
        assertEquals(withNulls.enabled, restoredNulls.enabled)
        assertEquals(withNulls.endpoint, restoredNulls.endpoint)
        assertNull(restoredNulls.lastUploadAtMillis)
        assertNull(restoredNulls.lastDownloadAtMillis)

        val fallback = ReadingStyle.fromJson(JSONObject("{}"))
        assertEquals(ReadingStyle(), fallback)
    }

    @Test
    fun `ambient glow source defaults to bookCover and survives json roundtrip`() {
        assertEquals(AmbientGlowSource.bookCover, ReadingStyle().ambientGlowSource)
        assertEquals(AmbientGlowSource.bookCover, AmbientGlowSource.fromName(null))
        assertEquals(AmbientGlowSource.bookCover, AmbientGlowSource.fromName("unknown"))
        assertEquals(AmbientGlowSource.appTheme, AmbientGlowSource.fromName("appTheme"))

        val themed = ReadingStyle(ambientGlowSource = AmbientGlowSource.appTheme)
        val restored = ReadingStyle.fromJson(themed.toJson())
        assertEquals(AmbientGlowSource.appTheme, restored.ambientGlowSource)
    }

    @Test
    fun `defaultBookStorageMode defaults to LINKED_URI and roundTrips`() {
        assertEquals(BookStorageMode.LINKED_URI, ReadingStyle().defaultBookStorageMode)
        assertEquals(BookStorageMode.LINKED_URI, ReadingStyle.fromJson(JSONObject("{}")).defaultBookStorageMode)

        val managed = ReadingStyle(defaultBookStorageMode = BookStorageMode.MANAGED_COPY)
        val restored = ReadingStyle.fromJson(managed.toJson())
        assertEquals(BookStorageMode.MANAGED_COPY, restored.defaultBookStorageMode)
    }

    @Test
    fun themeColorSource_migratesLegacyAppThemeAndAmbientGlowSource() {
        val coverFromLegacy = ReadingStyle.fromJson(
            JSONObject(mapOf("appTheme" to "wallpaper", "ambientGlowSource" to "bookCover")),
        )
        assertEquals(ThemeColorSource.bookCover, coverFromLegacy.themeColorSource)
        assertNull(coverFromLegacy.customThemeColorValue)

        val wallpaperFromLegacy = ReadingStyle.fromJson(
            JSONObject(mapOf("appTheme" to "wallpaper", "ambientGlowSource" to "appTheme")),
        )
        assertEquals(ThemeColorSource.wallpaper, wallpaperFromLegacy.themeColorSource)
        assertNull(wallpaperFromLegacy.customThemeColorValue)

        val wineFromLegacy = ReadingStyle.fromJson(
            JSONObject(mapOf("appTheme" to "wine", "ambientGlowSource" to "bookCover")),
        )
        assertEquals(ThemeColorSource.custom, wineFromLegacy.themeColorSource)
        assertEquals(AppThemeId.wine.seedColor.toArgb(), wineFromLegacy.customThemeColorValue)

        val greenFromLegacy = ReadingStyle.fromJson(
            JSONObject(mapOf("appTheme" to "green")),
        )
        assertEquals(ThemeColorSource.custom, greenFromLegacy.themeColorSource)
        assertEquals(AppThemeId.green.seedColor.toArgb(), greenFromLegacy.customThemeColorValue)

        val roundTripped = ReadingStyle(
            themeColorSource = ThemeColorSource.custom,
            customThemeColorValue = 0xFF112233.toInt(),
            recentCustomColors = listOf(0xFF112233.toInt(), 0xFF445566.toInt()),
            keepScreenOn = false,
            trackReadingStats = false,
        )
        assertEquals(roundTripped, ReadingStyle.fromJson(roundTripped.toJson()))
    }

    @Test
    fun bookReadingOverride_roundTripsCalculatesDiffsAndAppliesCleanly() {
        val global = ReadingStyle(
            fontSize = 20f,
            fontWeightValue = 400,
            lineHeight = 1.85f,
            paragraphSpacing = 14f,
            letterSpacing = 0.4f,
            pageMargin = 28f,
            verticalMargin = 48f,
            firstLineIndent = true,
            dimJapaneseText = false,
            fontName = null,
            fontPath = null,
            readingFlow = ReadingFlowMode.cover,
            readerBackground = ReaderBackgroundId.warm,
            autoNightPaper = true,
            keepScreenOn = false,
            trackReadingStats = false,
            themeColorSource = ThemeColorSource.wallpaper,
        )
        val baseOverride = BookReadingOverride.fromGlobal(global)
        assertEquals(0, baseOverride.diffCountAgainst(global))
        assertEquals(global, global.applyOverride(baseOverride))

        val modified = baseOverride.copy(
            fontSize = 24f,
            readerBackground = ReaderBackgroundId.paper,
            firstLineIndent = false,
        )
        assertEquals(3, modified.diffCountAgainst(global))
        assertEquals(modified, BookReadingOverride.fromJson(modified.toJson()))

        val effective = global.withBookOverrideApplied(modified)
        assertEquals(24f, effective.fontSize, 0.001f)
        assertEquals(ReaderBackgroundId.paper, effective.readerBackground)
        assertFalse(effective.firstLineIndent)
        assertEquals(ThemeColorSource.wallpaper, effective.themeColorSource)
        assertFalse(effective.keepScreenOn)
        assertFalse(effective.trackReadingStats)
    }

    @Test
    fun bookReadingOverride_scopeBannerDismissedRoundTripsAndDoesNotAffectDiffCount() {
        val global = ReadingStyle(fontSize = 20f, lineHeight = 1.85f)

        val defaultOverride = BookReadingOverride.fromGlobal(global)
        assertFalse(defaultOverride.scopeBannerDismissed)
        assertEquals(0, defaultOverride.diffCountAgainst(global))

        val legacyJson = defaultOverride.toJson().apply { remove("scopeBannerDismissed") }
        val fromLegacy = BookReadingOverride.fromJson(legacyJson)
        assertNotNull(fromLegacy)
        assertFalse(fromLegacy!!.scopeBannerDismissed)

        val dismissedOnly = global.toBookReadingOverride(scopeBannerDismissed = true)
        assertTrue(dismissedOnly.scopeBannerDismissed)
        assertEquals(0, dismissedOnly.diffCountAgainst(global))

        val roundTripped = BookReadingOverride.fromJson(dismissedOnly.toJson())
        assertEquals(dismissedOnly, roundTripped)
        assertTrue(roundTripped!!.scopeBannerDismissed)

        val dismissedWithFontDiff = dismissedOnly.copy(fontSize = 24f)
        assertEquals(1, dismissedWithFontDiff.diffCountAgainst(global))
        assertTrue(BookReadingOverride.fromJson(dismissedWithFontDiff.toJson())!!.scopeBannerDismissed)
    }

    @Test
    fun appViewModel_temporaryOverridePreservesBrightnessPolicyAndColorHistoryIsCapped() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        repo.saveStyle(ReadingStyle(brightnessMode = AppBrightnessMode.scheduled))
        repo.saveBooksSync(emptyList())

        val vm = AppViewModel(app)
        try {
            val deadline = System.currentTimeMillis() + 5_000L
            while (vm.loading.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
            }
            assertFalse(vm.loading.value)
            // Scheduled brightness policy persists cleanly across app restarts
            assertEquals(AppBrightnessMode.scheduled, vm.style.value.brightnessMode)

            assertEquals(AppearanceOverride.none, vm.temporaryAppearanceOverride.value)
            vm.cycleQuickAppearanceOverride(currentlyDark = false)
            assertEquals(AppearanceOverride.dark, vm.temporaryAppearanceOverride.value)
            assertEquals(AppBrightnessMode.scheduled, vm.style.value.brightnessMode)

            vm.cycleQuickAppearanceOverride(currentlyDark = true)
            assertEquals(AppearanceOverride.none, vm.temporaryAppearanceOverride.value)
            assertEquals(AppBrightnessMode.scheduled, vm.style.value.brightnessMode)

            vm.cycleQuickAppearanceOverride(currentlyDark = true)
            assertEquals(AppearanceOverride.light, vm.temporaryAppearanceOverride.value)
            vm.setBrightnessPolicy(AppBrightnessMode.dark)
            assertEquals(AppearanceOverride.none, vm.temporaryAppearanceOverride.value)
            assertEquals(AppBrightnessMode.dark, vm.style.value.brightnessMode)

            val colors = listOf(0xFF111111.toInt(), 0xFF222222.toInt(), 0xFF333333.toInt(), 0xFF444444.toInt(), 0xFF555555.toInt(), 0xFF666666.toInt(), 0xFF777777.toInt(), 0xFF333333.toInt())
            for (c in colors) vm.setCustomThemeColor(c)
            assertEquals(ThemeColorSource.custom, vm.style.value.themeColorSource)
            assertEquals(0xFF333333.toInt(), vm.style.value.customThemeColorValue)
            assertEquals(6, vm.style.value.recentCustomColors.size)
            assertEquals(0xFF333333.toInt(), vm.style.value.recentCustomColors.first())

            vm.setThemeColorSource(ThemeColorSource.bookCover)
            assertEquals(ThemeColorSource.bookCover, vm.style.value.themeColorSource)
            assertEquals(AmbientGlowSource.bookCover, vm.style.value.ambientGlowSource)

            vm.setTrackReadingStats(false)
            vm.recordReadingDuration("b1", 120)
            assertEquals(0L, vm.readingSecondsForBook("b1"))
            vm.setTrackReadingStats(true)
            vm.recordReadingDuration("b1", 45)
            assertEquals(45L, vm.readingSecondsForBook("b1"))
        } finally {
            vm.shutdownForTest()
        }
    }

    @Test
    fun appViewModel_perBookOverrideResetsOnlyTargetCacheAndPromoteUpdatesGlobal() {
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        repo.saveStyle(ReadingStyle(fontSize = 20f))
        val ch1 = ReaderChapter(title = "C1", href = "c1.html", filePath = "", cachedPageCount = 12)
        val ch2 = ReaderChapter(title = "C1", href = "c1.html", filePath = "", cachedPageCount = 18)
        val b1 = BookEntry(id = "b1", title = "Book 1", author = "A", format = BookFormat.txt, bookDir = "", sourcePath = "", importedAtMillis = 1L, chapters = listOf(ch1))
        val b2 = BookEntry(id = "b2", title = "Book 2", author = "B", format = BookFormat.txt, bookDir = "", sourcePath = "", importedAtMillis = 2L, chapters = listOf(ch2))
        repo.saveBooksSync(listOf(b1, b2))

        val vm = AppViewModel(app)
        try {
            val deadline = System.currentTimeMillis() + 5_000L
            while (vm.loading.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
            }
            assertFalse(vm.loading.value)

            vm.enableBookLayoutOverride("b1")
            assertNotNull(vm.books.value.first { it.id == "b1" }.readingOverride)
            assertNull(vm.books.value.first { it.id == "b2" }.readingOverride)

            vm.updateBookLayoutOverride("b1") { it.copy(fontSize = 25f) }
            val afterUpdateB1 = vm.books.value.first { it.id == "b1" }
            val afterUpdateB2 = vm.books.value.first { it.id == "b2" }
            assertEquals(25f, afterUpdateB1.readingOverride!!.fontSize, 0.001f)
            assertNull(afterUpdateB1.chapters.first().cachedPageCount)
            assertEquals(18, afterUpdateB2.chapters.first().cachedPageCount)

            vm.promoteBookLayoutOverrideToGlobal("b1")
            assertEquals(25f, vm.style.value.fontSize, 0.001f)
            assertNull(vm.books.value.first { it.id == "b1" }.readingOverride)
            assertNull(vm.books.value.first { it.id == "b2" }.chapters.first().cachedPageCount)

            vm.updateBookLayoutOverride("b1") { it.copy(fontSize = 18f) }
            assertNotNull(vm.books.value.first { it.id == "b1" }.readingOverride)
            vm.resetBookLayoutOverrideToGlobal("b1")
            assertNull(vm.books.value.first { it.id == "b1" }.readingOverride)
        } finally {
            vm.shutdownForTest()
        }
    }

    @Test
    fun cloudSyncSettings_readsLegacyPlaintextAndRoundTripsOnSave() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences(BookRepository.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(
            BookRepository.KEY_CLOUD_SYNC,
            """{"enabled":true,"endpoint":"https://dav.example.com","username":"u","password":"legacy-password"}""",
        ).commit()

        val repo = BookRepository(app)
        val loaded = repo.loadCloudSyncSettings()
        assertEquals("legacy-password", loaded.password)

        repo.saveCloudSyncSettings(loaded)
        val reloaded = repo.loadCloudSyncSettings()
        assertEquals("legacy-password", reloaded.password)
    }

    @Test
    fun brightnessMode_cyclesThreeStatesAndPersistsScheduledHoursRoundTrip() {
        val scheduledJson = ReadingStyle(
            brightnessMode = AppBrightnessMode.scheduled,
            dayStartHour = 6,
            nightStartHour = 21,
        ).toJson()
        val restored = ReadingStyle.fromJson(scheduledJson)
        assertEquals(AppBrightnessMode.scheduled, restored.brightnessMode)
        assertEquals(6, restored.dayStartHour)
        assertEquals(21, restored.nightStartHour)

        // System dark: system -> light -> dark -> system
        var s = ReadingStyle(brightnessMode = AppBrightnessMode.system)
        s = s.copy(brightnessMode = s.nextCycleBrightnessMode(isSystemDark = true))
        assertEquals(AppBrightnessMode.light, s.brightnessMode)
        s = s.copy(brightnessMode = s.nextCycleBrightnessMode(isSystemDark = true))
        assertEquals(AppBrightnessMode.dark, s.brightnessMode)
        s = s.copy(brightnessMode = s.nextCycleBrightnessMode(isSystemDark = true))
        assertEquals(AppBrightnessMode.system, s.brightnessMode)

        // System light: system -> dark -> light -> system
        var l = ReadingStyle(brightnessMode = AppBrightnessMode.system)
        l = l.copy(brightnessMode = l.nextCycleBrightnessMode(isSystemDark = false))
        assertEquals(AppBrightnessMode.dark, l.brightnessMode)
        l = l.copy(brightnessMode = l.nextCycleBrightnessMode(isSystemDark = false))
        assertEquals(AppBrightnessMode.light, l.brightnessMode)
        l = l.copy(brightnessMode = l.nextCycleBrightnessMode(isSystemDark = false))
        assertEquals(AppBrightnessMode.system, l.brightnessMode)

        // AppViewModel.toggleDayNight clears temporary override and cycles cleanly
        val app: Application = RuntimeEnvironment.getApplication()
        val repo = BookRepository(app)
        repo.saveStyle(ReadingStyle(brightnessMode = AppBrightnessMode.system))
        repo.saveBooksSync(emptyList())
        val vm = AppViewModel(app)
        try {
            val deadline = System.currentTimeMillis() + 5_000L
            while (vm.loading.value && System.currentTimeMillis() < deadline) {
                Thread.sleep(20)
            }
            vm.cycleQuickAppearanceOverride(currentlyDark = false)
            assertEquals(AppearanceOverride.dark, vm.temporaryAppearanceOverride.value)

            vm.toggleDayNight(isSystemDark = false)
            assertEquals(AppearanceOverride.none, vm.temporaryAppearanceOverride.value)
            assertEquals(AppBrightnessMode.dark, vm.style.value.brightnessMode)
            vm.toggleDayNight(isSystemDark = false)
            assertEquals(AppBrightnessMode.light, vm.style.value.brightnessMode)
            vm.toggleDayNight(isSystemDark = false)
            assertEquals(AppBrightnessMode.system, vm.style.value.brightnessMode)
        } finally {
            vm.shutdownForTest()
        }
    }

    @Test
    fun surfaceMaterialMode_roundTripsAndResolvesApiAndPowerSaveTiers() {
        // Default legacy JSON without surfaceMaterialMode defaults to liquidGlass
        val legacy = ReadingStyle.fromJson(JSONObject())
        assertEquals(SurfaceMaterialMode.liquidGlass, legacy.surfaceMaterialMode)

        // All 3 tiers round-trip cleanly through JSON
        for (tier in SurfaceMaterialMode.entries) {
            val style = ReadingStyle(surfaceMaterialMode = tier)
            assertEquals(tier, ReadingStyle.fromJson(style.toJson()).surfaceMaterialMode)
        }

        // Runtime capability resolution:
        // - Android 13+ (API 33+) honors all 3 tiers when not in OS power-save
        assertEquals(SurfaceMaterialMode.liquidGlass, SurfaceMaterialMode.liquidGlass.resolvedForRuntime(33, false))
        assertEquals(SurfaceMaterialMode.frostedGlass, SurfaceMaterialMode.frostedGlass.resolvedForRuntime(33, false))
        assertEquals(SurfaceMaterialMode.cleanMinimal, SurfaceMaterialMode.cleanMinimal.resolvedForRuntime(33, false))

        // - Android 12 (API 31) degrades liquidGlass -> frostedGlass
        assertEquals(SurfaceMaterialMode.frostedGlass, SurfaceMaterialMode.liquidGlass.resolvedForRuntime(31, false))
        assertEquals(SurfaceMaterialMode.frostedGlass, SurfaceMaterialMode.frostedGlass.resolvedForRuntime(31, false))
        assertFalse(SurfaceMaterialMode.liquidGlass.isSupportedOnApi(31))
        assertTrue(SurfaceMaterialMode.frostedGlass.isSupportedOnApi(31))

        // - Android 11 (API 30) degrades both glass tiers -> cleanMinimal
        assertEquals(SurfaceMaterialMode.cleanMinimal, SurfaceMaterialMode.liquidGlass.resolvedForRuntime(30, false))
        assertEquals(SurfaceMaterialMode.cleanMinimal, SurfaceMaterialMode.frostedGlass.resolvedForRuntime(30, false))

        // - System power save always resolves to cleanMinimal
        assertEquals(SurfaceMaterialMode.cleanMinimal, SurfaceMaterialMode.liquidGlass.resolvedForRuntime(35, true))
        assertEquals(SurfaceMaterialMode.cleanMinimal, SurfaceMaterialMode.frostedGlass.resolvedForRuntime(35, true))

        // Feature capability flags per tier
        assertTrue(SurfaceMaterialMode.liquidGlass.usesRealtimeBackdrop)
        assertTrue(SurfaceMaterialMode.liquidGlass.usesOpticalRefraction)
        assertTrue(SurfaceMaterialMode.liquidGlass.usesDynamicDropletShaders)

        assertTrue(SurfaceMaterialMode.frostedGlass.usesRealtimeBackdrop)
        assertFalse(SurfaceMaterialMode.frostedGlass.usesOpticalRefraction)
        assertFalse(SurfaceMaterialMode.frostedGlass.usesDynamicDropletShaders)

        assertFalse(SurfaceMaterialMode.cleanMinimal.usesRealtimeBackdrop)
        assertFalse(SurfaceMaterialMode.cleanMinimal.usesOpticalRefraction)
        assertFalse(SurfaceMaterialMode.cleanMinimal.usesDynamicDropletShaders)
    }

    @Test
    fun p2MangaAndChineseScriptSettings_defaultNormalizeAndRoundTrip() {
        val defaults = ReadingStyle()
        assertEquals("standard", defaults.mangaEnhancePreset)
        assertTrue(defaults.mangaLoupeEnabled)
        assertFalse(defaults.mangaRtlEnabled)
        assertTrue(defaults.mangaDoublePageLandscape)
        assertEquals("original", defaults.chineseScriptMode)

        // Legacy JSON missing all 5 keys restores exact backward-compatible defaults
        val legacy = ReadingStyle.fromJson(JSONObject("{}"))
        assertEquals("standard", legacy.mangaEnhancePreset)
        assertTrue(legacy.mangaLoupeEnabled)
        assertFalse(legacy.mangaRtlEnabled)
        assertTrue(legacy.mangaDoublePageLandscape)
        assertEquals("original", legacy.chineseScriptMode)

        // Unknown / messy values normalize safely
        val normalized = ReadingStyle.fromJson(
            JSONObject(
                mapOf(
                    "mangaEnhancePreset" to "bogus_preset",
                    "chineseScriptMode" to "to_traditional",
                ),
            ),
        )
        assertEquals("standard", normalized.mangaEnhancePreset)
        assertEquals("traditional", normalized.chineseScriptMode)

        // Custom values round-trip cleanly
        val custom = ReadingStyle(
            mangaEnhancePreset = "crisp",
            mangaLoupeEnabled = false,
            mangaRtlEnabled = true,
            mangaDoublePageLandscape = false,
            chineseScriptMode = "simplified",
        )
        val restored = ReadingStyle.fromJson(custom.toJson())
        assertEquals("crisp", restored.mangaEnhancePreset)
        assertFalse(restored.mangaLoupeEnabled)
        assertTrue(restored.mangaRtlEnabled)
        assertFalse(restored.mangaDoublePageLandscape)
        assertEquals("simplified", restored.chineseScriptMode)
    }
}
