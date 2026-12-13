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
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.test.assertIsNotDisplayed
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
import com.squartor.reader.SharedTopChromeBar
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
import com.squartor.reader.ui.glass.LiquidNavigationDock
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
import com.squartor.reader.ui.glass.withCleanDockFrostedLook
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
class GlassDockComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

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
                    LiquidNavigationDock(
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
                    LiquidNavigationDock(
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
        assertEquals(0.94f, captured.first().highlightIntensity, 0.001f)
        captured.forEach { g ->
            assertTrue("Dark glass brightness should stay anchored (>=0.36): ${g.brightness}", g.brightness >= 0.36f)
            assertTrue("Dark glass dimming should stay restrained (<=0.02): ${g.dimming}", g.dimming <= 0.021f)
            assertTrue(
                "Dark glass specular highlight should preserve crisp iOS 26 edge glint ([0.90, 1.12]): ${g.highlightIntensity}",
                g.highlightIntensity >= 0.90f && g.highlightIntensity <= 1.12f,
            )
        }
        // Dark Chrome uses softly elevated smoked-charcoal translucent tint (#1E1E28) over #0C0C11 canvas
        val darkChrome = captured.first()
        assertEquals(0x1E / 255f, darkChrome.tint.red, 0.005f)
        assertEquals(0x1E / 255f, darkChrome.tint.green, 0.005f)
        assertEquals(0x28 / 255f, darkChrome.tint.blue, 0.005f)
        assertEquals("Dark floating Chrome should have zero drop shadow", 0f, darkChrome.shadowOpacity, 0.0001f)
    }

    @Test
    fun lightModeGlass_staysCrystalClearAtLowBlurWithSaturationCompensation() {
        val lightPalette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        lateinit var lowBlurGlass: Glass
        lateinit var midBlurGlass: Glass
        lateinit var fullBlurGlass: Glass
        composeRule.setContent {
            lowBlurGlass = rememberIos27Glass(
                style = ReadingStyle(glassBlurLevel = 0.09f, glassDistortionLevel = 0.74f),
                palette = lightPalette,
                variant = Ios27GlassVariant.Chrome,
                appearanceOverride = GlassAppearance.Light,
            )
            midBlurGlass = rememberIos27Glass(
                style = ReadingStyle(glassBlurLevel = 0.50f, glassDistortionLevel = 0.50f),
                palette = lightPalette,
                variant = Ios27GlassVariant.Chrome,
                appearanceOverride = GlassAppearance.Light,
            )
            fullBlurGlass = rememberIos27Glass(
                style = ReadingStyle(glassBlurLevel = 1.0f, glassDistortionLevel = 0.50f),
                palette = lightPalette,
                variant = Ios27GlassVariant.Chrome,
                appearanceOverride = GlassAppearance.Light,
            )
        }
        composeRule.waitForIdle()

        assertTrue("Light low-blur tint should stay crystal clear (<0.03): ${lowBlurGlass.tint.alpha}", lowBlurGlass.tint.alpha < 0.03f)
        assertTrue("Light mid-blur tint should stay restrained (<0.12) so specular rim stays bright: ${midBlurGlass.tint.alpha}", midBlurGlass.tint.alpha < 0.12f)
        assertTrue("Light glass nonlinear brightness should ramp with slider: low=${lowBlurGlass.brightness}, mid=${midBlurGlass.brightness}, full=${fullBlurGlass.brightness}",
            lowBlurGlass.brightness < midBlurGlass.brightness && midBlurGlass.brightness < fullBlurGlass.brightness && fullBlurGlass.brightness >= 0.55f)
        assertTrue("Light glass should apply iOS-style saturation compensation (>=1.22): ${lowBlurGlass.saturation}", lowBlurGlass.saturation >= 1.22f)
        assertTrue("Light tint alpha should ramp smoothly with blur: low=${lowBlurGlass.tint.alpha}, mid=${midBlurGlass.tint.alpha}, full=${fullBlurGlass.tint.alpha}",
            lowBlurGlass.tint.alpha < midBlurGlass.tint.alpha && midBlurGlass.tint.alpha < fullBlurGlass.tint.alpha)
        assertTrue("Light full-blur auxiliary tint should stay translucent (0.20..0.30) without smothering refraction: ${fullBlurGlass.tint.alpha}",
            fullBlurGlass.tint.alpha in 0.20f..0.30f)

        val lightDockGlass = lowBlurGlass.withCleanDockFrostedLook(isLight = true, blurLevel = 0.09f)
        assertTrue("Light Dock glass must preserve saturation compensation (>=1.22): ${lightDockGlass.saturation}", lightDockGlass.saturation >= 1.22f)
        val darkDockGlass = lowBlurGlass.withCleanDockFrostedLook(isLight = false, blurLevel = 0.09f)
        assertEquals(1.04f, darkDockGlass.saturation, 0.001f)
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
                                label = "选择书籍导入",
                                icon = Icons.Rounded.UploadFile,
                                subItems = listOf(
                                    VitroGlassPopoverItem(
                                        label = "多选电子书文件",
                                        icon = Icons.Rounded.UploadFile,
                                        closeParentOnClick = true,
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
                                label = "批量选择",
                                icon = Icons.Rounded.SelectAll,
                                onClick = { enteredBatch++ },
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
        composeRule.onNodeWithText("选择书籍导入").assertIsDisplayed()
        composeRule.onNodeWithText("批量选择").assertIsDisplayed()
        composeRule.onNodeWithText("新建书架分组").assertIsDisplayed()
        composeRule.onNodeWithText("多选电子书文件").assertDoesNotExist()
        composeRule.onNodeWithText("扫描导入文件夹").assertDoesNotExist()

        composeRule.onNodeWithText("选择书籍导入").performClick()
        composeRule.waitForIdle()
        assertTrue(menuOpen)
        // Apple stacked cascade: recessed parent card remains visible behind elevated child card
        composeRule.onNodeWithText("选择书籍导入").assertIsDisplayed()
        composeRule.onNodeWithText("多选电子书文件").assertIsDisplayed()
        composeRule.onNodeWithText("扫描导入文件夹").assertIsDisplayed()
        composeRule.onNodeWithText("批量选择").assertIsDisplayed()
        val backHeaderBounds = composeRule.onNodeWithText("选择书籍导入").fetchSemanticsNode().boundsInRoot
        val subFileBounds = composeRule.onNodeWithText("多选电子书文件").fetchSemanticsNode().boundsInRoot
        val subFolderBounds = composeRule.onNodeWithText("扫描导入文件夹").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected stacked cascade header above sub-items (${backHeaderBounds.bottom} vs ${subFileBounds.top}, ${subFolderBounds.top})",
            backHeaderBounds.bottom <= subFileBounds.top + 8f && subFileBounds.bottom <= subFolderBounds.top + 8f,
        )

        // Tapping a default sub-item (closeParentOnClick = false) executes action & collapses ONLY the L2 child card
        composeRule.onNodeWithText("扫描导入文件夹").performClick()
        composeRule.waitForIdle()
        assertEquals(1, pickedFolder)
        assertTrue(menuOpen)
        composeRule.onNodeWithText("批量选择").assertIsDisplayed()
        composeRule.onNodeWithText("扫描导入文件夹").assertDoesNotExist()

        // Re-open child cascade and tap header `^` to collapse back to L1 without dismissing L1
        composeRule.onNodeWithText("选择书籍导入").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择书籍导入").performClick()
        composeRule.waitForIdle()
        assertTrue(menuOpen)
        composeRule.onNodeWithText("多选电子书文件").assertDoesNotExist()

        // Re-open child cascade and tap a `closeParentOnClick = true` leaf action -> closes entire menu
        composeRule.onNodeWithText("选择书籍导入").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("多选电子书文件").performClick()
        composeRule.waitForIdle()
        assertEquals(1, pickedFiles)
        assertEquals(1, pickedFolder)
        assertEquals(0, openedNewShelf)
        assertEquals(0, enteredBatch)
        assertFalse(menuOpen)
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
            assertEquals("Power-save glass should disable Vitro blur completely", 0.dp, glass.blurRadius)
        }
        composeRule.onNodeWithText("继续阅读 · ", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("最近阅读").assertIsDisplayed()
    }

    @Test
    fun rememberIos27Glass_enablesUnifiedSingleLayerSdfShadowAndInteractiveStretchOnFloatingChrome() {
        val lightPalette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        val captured = mutableMapOf<Ios27GlassVariant, io.github.itshedimisawi.vitro.Glass>()
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalPowerSaveMode provides false,
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                LocalReadingStyle provides ReadingStyle(),
                LocalVitroBackdrop provides backdrop,
            ) {
                for (variant in Ios27GlassVariant.entries) {
                    captured[variant] = rememberIos27Glass(
                        style = ReadingStyle(),
                        palette = lightPalette,
                        variant = variant,
                        isInteractive = true,
                        appearanceOverride = GlassAppearance.Light,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(Ios27GlassVariant.entries.size, captured.size)
        for (floating in listOf(
            Ios27GlassVariant.Chrome,
            Ios27GlassVariant.ReaderControl,
            Ios27GlassVariant.ReaderSheet,
        )) {
            val g = captured.getValue(floating)
            assertTrue("Floating $floating should preserve Vitro native interactive stretch", g.isInteractive)
            assertTrue("Floating $floating should enable Vitro native SDF shadow radius", g.shadowRadius > 0.dp)
            assertTrue("Floating $floating should enable Vitro native SDF shadow opacity", g.shadowOpacity > 0f)
            if (floating != Ios27GlassVariant.ReaderSheet) {
                assertTrue("Light floating $floating Fresnel contact edge should stay tight (<=4dp): ${g.shadowRadius}", g.shadowRadius <= 4.dp)
                assertTrue("Light floating $floating Fresnel contact edge should stay whisper-light (<=0.12f): ${g.shadowOpacity}", g.shadowOpacity <= 0.12f)
            }
        }
        for (inline in listOf(
            Ios27GlassVariant.Card,
            Ios27GlassVariant.FusibleCard,
            Ios27GlassVariant.SubtlePill,
            Ios27GlassVariant.AccentPill,
        )) {
            val g = captured.getValue(inline)
            assertEquals("Inline $inline should stay zero-shadow for scrolling FPS", 0.dp, g.shadowRadius)
            assertEquals("Inline $inline should stay zero-shadow for scrolling FPS", 0f, g.shadowOpacity, 0.0001f)
        }
    }

    @Test
    fun liquidNavigationDock_togglesContextualOrbAndTabSelectionAcrossResizes() {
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
                    LiquidNavigationDock(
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
    fun liquidNavigationDock_hiddenAndRevealTransitionsSettleWithoutSpinning() {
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
                    LiquidNavigationDock(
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
    fun liquidNavigationDock_offscreenSettledUnmountsChromeAndReportsCallback() {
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
                    LiquidNavigationDock(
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
    fun liquidNavigationDock_unmountWhenOffscreenFalseRetainsWarmTreeAndRevealsCleanly() {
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
                    LiquidNavigationDock(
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
                    when {
                        powerSave || level <= 0.005f -> {
                            assertEquals(
                                "Expected 0dp crystal-clear LiquidGlass blur for $variant/$level/$powerSave",
                                0f,
                                g.blurRadius.value,
                                0.0001f,
                            )
                        }
                        else -> {
                            assertTrue(
                                "Expected iOS 26 controlled optical blur (0..6.4dp) for $variant/$level, was ${g.blurRadius} (blurPx=$blurPx)",
                                g.blurRadius.value > 0f && g.blurRadius.value <= 6.401f,
                            )
                        }
                    }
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

        // Close menu and let Glasmio V2 absorb + vertical recoil spring settle back to orb
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { visible = false }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(950L)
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
                        LiquidNavigationDock(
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

        // Close menu and step frame-by-frame across Glasmio V2 absorb + recoil spring
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot { showMenu = false }
        }
        repeat(60) {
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
                    LiquidNavigationDock(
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
    fun lightColorWashPalette_preservesReadableSoftWhiteInkAcrossAllHues() {
        val seeds = listOf(
            androidx.compose.ui.graphics.Color(0xFF1F7A4D), // Emerald (药师少女)
            androidx.compose.ui.graphics.Color(0xFFD25A4E), // Coral (加藤惠水洗色)
            androidx.compose.ui.graphics.Color(0xFF2B7AC9), // Sky Blue (败北女主)
            androidx.compose.ui.graphics.Color(0xFF7B5AC4), // Lavender (魔女之旅)
            androidx.compose.ui.graphics.Color(0xFFD9B23B), // Warm Amber
            androidx.compose.ui.graphics.Color(0xFF787E8C), // Neutral Slate
        )
        for (seed in seeds) {
            val wash = com.squartor.reader.ui.glass.computeLightColorWashPalette(seed)
            assertTrue("Soft white ink must stay bright for $seed", wash.inkPrimary.luminance() > 0.88f)
            assertTrue("Shadow must stay rich & darker than backdrop for $seed", wash.shadow.luminance() < wash.backdropTop.luminance())
            assertTrue("Highlight must stay softer than pure white for $seed", wash.highlight.luminance() < 0.72f)
            assertTrue("Dissolve bridge must stay airy sunlit pastel for $seed", wash.dissolveBridge.luminance() > 0.72f)
            val clearTint = wash.glassTintForBlur(0f)
            val midTint = wash.glassTintForBlur(0.5f)
            val tintedTint = wash.glassTintForBlur(1f)
            assertTrue("Glass tint must grow monotonically with blur", clearTint.alpha < midTint.alpha && midTint.alpha < tintedTint.alpha)
            assertTrue("CTA ink on crisp white pill must have >= 4.5:1 contrast", (1.05f / (wash.ctaInk.luminance() + 0.05f)) >= 4.5f)
        }
    }

    @Test
    fun darkColorWashPalette_preservesMoodyOledJewelContrastAcrossAllHues() {
        val seeds = listOf(
            androidx.compose.ui.graphics.Color(0xFF1F7A4D),
            androidx.compose.ui.graphics.Color(0xFFD25A4E),
            androidx.compose.ui.graphics.Color(0xFF2B7AC9),
            androidx.compose.ui.graphics.Color(0xFF7B5AC4),
            androidx.compose.ui.graphics.Color(0xFF787E8C),
        )
        for (seed in seeds) {
            val darkWash = com.squartor.reader.ui.glass.computeDarkColorWashPalette(seed)
            assertTrue("Dark mode ink must remain bright for $seed", darkWash.inkPrimary.luminance() > 0.88f)
            assertTrue("Dark duotone shadow must stay deep midnight for $seed", darkWash.duotoneShadow.luminance() < 0.04f)
            assertTrue("Dark duotone midtone must lift above shadow for $seed", darkWash.duotoneMid.luminance() > darkWash.duotoneShadow.luminance())
            assertTrue("Dark dissolve bridge must stay deep jewel (never milky white) for $seed", darkWash.dissolveBridge.luminance() < 0.14f)
        }
    }

    @Test
    fun sharedTopChromeBar_shelfRightIconsRemainVisibleAcrossTabAndMaterialSwitches() {
        val selectedTab = mutableIntStateOf(0)
        val coordinator = TabTransitionCoordinator(initialTab = 0)
        val showStatsDetail = mutableStateOf(false)
        val showImportPage = mutableStateOf(false)
        var materialMode by mutableStateOf(com.squartor.reader.model.SurfaceMaterialMode.liquidGlass)
        var searchClicks = 0
        var sortClicks = 0
        var moreClicks = 0
        var themeToggleClicks = 0
        val palette = darkAppPalettes[AppThemeId.wine]!!
        val host = com.squartor.reader.SharedTopChromeHost().apply {
            tab0OnToggleBrightness = { themeToggleClicks++ }
            tab1ShelfLabel = "默认书架"
            tab1ActionItems = listOf(
                com.squartor.reader.ui.screens.ShelfActionPillItem(
                    key = "search",
                    icon = Icons.Rounded.Add,
                    contentDescription = "搜索书架",
                    tint = palette.text,
                    animateIconChange = true,
                    onClick = { searchClicks++ },
                ),
                com.squartor.reader.ui.screens.ShelfActionPillItem(
                    key = "sort",
                    icon = Icons.Rounded.SelectAll,
                    contentDescription = "排序方式",
                    tint = palette.text,
                    onClick = { sortClicks++ },
                ),
                com.squartor.reader.ui.screens.ShelfActionPillItem(
                    key = "more",
                    icon = Icons.Rounded.UploadFile,
                    contentDescription = "更多操作",
                    tint = palette.text,
                    onClick = { moreClicks++ },
                ),
            )
        }

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val style = ReadingStyle(surfaceMaterialMode = materialMode)
            LaunchedEffect(selectedTab, coordinator) {
                coordinator.driveTabSelection(selectedTabState = selectedTab)
            }
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides materialMode,
                LocalVitroBackdrop provides if (materialMode.usesRealtimeBackdrop) backdrop else null,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    SharedTopChromeBar(
                        host = host,
                        selectedTabState = selectedTab,
                        palette = palette,
                        showStatsDetailState = showStatsDetail,
                        showImportPageState = showImportPage,
                        isTabPagerTransitioningState = coordinator.isTransitioningState,
                        transitionFromTabState = coordinator.fromTabState,
                        transitionToTabState = coordinator.toTabState,
                        transitionProgressState = coordinator.progress.asState(),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // 0. On Tab 0, tapping the right theme orb must trigger brightness toggle (not Tab 1's hidden "更多操作")
        composeRule.onNodeWithContentDescription("深浅色：跟随设备").assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(1, themeToggleClicks)
        assertEquals(0, moreClicks)

        // 1. Tab 0 -> Tab 1 in LiquidGlass
        composeRule.runOnIdle { selectedTab.intValue = 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索书架").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("更多操作").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, searchClicks)
        assertEquals(1, sortClicks)
        assertEquals(1, moreClicks)

        // 2. Tab 1 -> Tab 3 -> switch to CleanMinimal -> Tab 1
        composeRule.runOnIdle { selectedTab.intValue = 3 }
        composeRule.waitForIdle()
        composeRule.runOnIdle { materialMode = com.squartor.reader.model.SurfaceMaterialMode.cleanMinimal }
        composeRule.waitForIdle()
        composeRule.runOnIdle { selectedTab.intValue = 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索书架").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("更多操作").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(2, searchClicks)

        // 3. Tab 1 -> Tab 3 -> switch to FrostedGlass -> Tab 0 -> Tab 1
        composeRule.runOnIdle { selectedTab.intValue = 3 }
        composeRule.waitForIdle()
        composeRule.runOnIdle { materialMode = com.squartor.reader.model.SurfaceMaterialMode.frostedGlass }
        composeRule.waitForIdle()
        composeRule.runOnIdle { selectedTab.intValue = 0 }
        composeRule.waitForIdle()
        composeRule.runOnIdle { selectedTab.intValue = 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索书架").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("更多操作").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(3, searchClicks)

        // 4. Tab 2 -> Tab 3 -> Tab 1 directly (tests 3 -> 1 jump when lastChromeTab was 2)
        composeRule.runOnIdle { selectedTab.intValue = 2 }
        composeRule.waitForIdle()
        composeRule.runOnIdle { selectedTab.intValue = 3 }
        composeRule.waitForIdle()
        composeRule.runOnIdle { selectedTab.intValue = 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("搜索书架").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("更多操作").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(4, searchClicks)
    }

    @Test
    fun sharedPreBlurPolicy_matchesThreeTierMaterialModes() {
        // CleanMinimal: always bypasses pre-blur (0.0f scale, 0dp)
        assertEquals(
            0f,
            com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(0.5f, com.squartor.reader.model.SurfaceMaterialMode.cleanMinimal),
            0.0001f,
        )
        assertEquals(
            0f,
            com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(0.5f, com.squartor.reader.model.SurfaceMaterialMode.cleanMinimal),
            0.0001f,
        )
        // LiquidGlass: bypasses pre-blur across entire 0%..100% slider for crisp full-res crystal refraction
        assertEquals(
            0f,
            com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(0f, com.squartor.reader.model.SurfaceMaterialMode.liquidGlass),
            0.0001f,
        )
        assertEquals(
            0f,
            com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(0.15f, com.squartor.reader.model.SurfaceMaterialMode.liquidGlass),
            0.0001f,
        )
        assertEquals(
            0f,
            com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(0.5f, com.squartor.reader.model.SurfaceMaterialMode.liquidGlass),
            0.0001f,
        )
        assertEquals(
            0f,
            com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(1.0f, com.squartor.reader.model.SurfaceMaterialMode.liquidGlass),
            0.0001f,
        )
        // FrostedGlass: 1/4 res across entire slider range with lush frosted radius (2.6..7.0dp + bilinear softening)
        assertEquals(
            0.25f,
            com.squartor.reader.ui.glass.resolvePreBlurDownsampleScale(0f, com.squartor.reader.model.SurfaceMaterialMode.frostedGlass),
            0.0001f,
        )
        assertTrue(
            com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(0f, com.squartor.reader.model.SurfaceMaterialMode.frostedGlass) >= 2.5f,
        )
        assertTrue(
            com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(0.5f, com.squartor.reader.model.SurfaceMaterialMode.frostedGlass) >= 3.8f,
        )
        assertTrue(
            com.squartor.reader.ui.glass.computeSharedPreBlurFullResDp(1f, com.squartor.reader.model.SurfaceMaterialMode.frostedGlass) >= 6.8f,
        )
    }

    @Test
    fun sharedTopChromeBar_tab0DisplaysBackdropFilterLabelWhileTab1KeepsShelfName() {
        val selectedTab = mutableIntStateOf(0)
        val coordinator = TabTransitionCoordinator(initialTab = 0)
        val showStatsDetail = mutableStateOf(false)
        val showImportPage = mutableStateOf(false)
        var filterClicks = 0
        val palette = darkAppPalettes[AppThemeId.wine]!!
        val host = com.squartor.reader.SharedTopChromeHost().apply {
            tab1ShelfLabel = "默认书架"
            tab0OnToggleStyleSheet = { filterClicks++ }
        }

        assertEquals("背景滤镜", host.tab0BadgeText)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val style = ReadingStyle()
            LaunchedEffect(selectedTab, coordinator) {
                coordinator.driveTabSelection(selectedTabState = selectedTab)
            }
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    SharedTopChromeBar(
                        host = host,
                        selectedTabState = selectedTab,
                        palette = palette,
                        showStatsDetailState = showStatsDetail,
                        showImportPageState = showImportPage,
                        isTabPagerTransitioningState = coordinator.isTransitioningState,
                        transitionFromTabState = coordinator.fromTabState,
                        transitionToTabState = coordinator.toTabState,
                        transitionProgressState = coordinator.progress.asState(),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("背景滤镜").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, filterClicks)

        // Switching to Tab 1 Shelf morphs badge cleanly to active shelf name
        composeRule.runOnIdle { selectedTab.intValue = 1 }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("默认书架").assertIsDisplayed()

        // Returning to Tab 0 Reading Now restores "背景滤镜"
        composeRule.runOnIdle { selectedTab.intValue = 0 }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("背景滤镜").assertIsDisplayed()
    }

    @Test
    fun statsPureAllShowcaseMode_hidesTopChromeAndMainDockAndRestoresOnExit() {
        val selectedTab = mutableIntStateOf(2)
        val coordinator = TabTransitionCoordinator(initialTab = 2)
        val showStatsDetail = mutableStateOf(false)
        val showImportPage = mutableStateOf(false)
        val statsHost = com.squartor.reader.ui.screens.StatsAdaptiveChromeHost()
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        val topHost = com.squartor.reader.SharedTopChromeHost().apply {
            tab2PeriodLabel = "本月"
            tab2DurationShort = "48分钟"
        }
        var dockOffscreenSettled by mutableStateOf<Boolean?>(null)

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val style = ReadingStyle()
            LaunchedEffect(selectedTab, coordinator) {
                coordinator.driveTabSelection(selectedTabState = selectedTab)
            }
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                LocalVitroBackdrop provides backdrop,
                com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost provides statsHost,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    SharedTopChromeBar(
                        host = topHost,
                        selectedTabState = selectedTab,
                        palette = palette,
                        showStatsDetailState = showStatsDetail,
                        showImportPageState = showImportPage,
                        isTabPagerTransitioningState = coordinator.isTransitioningState,
                        transitionFromTabState = coordinator.fromTabState,
                        transitionToTabState = coordinator.toTabState,
                        transitionProgressState = coordinator.progress.asState(),
                    )
                    LiquidNavigationDock(
                        selectedIndex = 2,
                        selectedIndexState = selectedTab,
                        palette = palette,
                        hidden = false,
                        onSelected = { selectedTab.intValue = it },
                        onOffscreenSettledChanged = { dockOffscreenSettled = it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        assertEquals(false, dockOffscreenSettled)
        // 2 nodes in LiquidNavigationDock (base + glass lens) + 1 pre-mounted Tab 3 slot in SharedTopChromeBar
        composeRule.onAllNodesWithText("设置").assertCountEquals(3)
        composeRule.onAllNodesWithText("统计").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("本月", substring = true).assertIsDisplayed()

        // Entering Stats `All` pure showcase unmounts Main Dock (removing its 2 "设置" nodes) and parks SharedTopChromeBar offscreen
        composeRule.runOnIdle { statsHost.pureAllShowcaseModeState.value = true }
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.waitForIdle()
        assertEquals(true, dockOffscreenSettled)
        composeRule.onAllNodesWithText("设置").assertCountEquals(1)
        composeRule.onNodeWithText("设置").assertIsNotDisplayed()
        composeRule.onNodeWithText("统计").assertIsNotDisplayed()
        composeRule.onNodeWithText("本月", substring = true).assertIsNotDisplayed()

        // Returning to Week/Month/Year restores BOTH cleanly
        composeRule.runOnIdle { statsHost.pureAllShowcaseModeState.value = false }
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitForIdle()
        assertEquals(false, dockOffscreenSettled)
        composeRule.onAllNodesWithText("设置").assertCountEquals(3)
        composeRule.onAllNodesWithText("统计").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("本月", substring = true).assertIsDisplayed()

        // Switching away from Tab 2 keeps Dock visible even if flag were toggled while off-tab
        composeRule.runOnIdle {
            statsHost.pureAllShowcaseModeState.value = true
            selectedTab.intValue = 1
        }
        composeRule.mainClock.advanceTimeBy(650L)
        composeRule.waitForIdle()
        assertEquals(false, dockOffscreenSettled)
        composeRule.onAllNodesWithText("书架").onFirst().assertIsDisplayed()
    }

    @Test
    fun cleanMinimalDockPolarity_ignoresStatsPhotoWallOverrideInLightAndDark() {
        // Pure polarity resolver invariants: CleanMinimal locks strictly to app theme polarity
        assertEquals(
            Pair(0f, 0f),
            com.squartor.reader.ui.glass.resolveDockEffectiveSurfacePolarity(
                appIsLight = true,
                usesRealtimeBackdrop = false,
                adaptiveSurfaceOverride = false,
                hasAdaptiveOverrideState = true,
                legacyPhotoOverlayMode = true,
            ),
        )
        assertEquals(
            Pair(1f, 0f),
            com.squartor.reader.ui.glass.resolveDockEffectiveSurfacePolarity(
                appIsLight = false,
                usesRealtimeBackdrop = false,
                adaptiveSurfaceOverride = true,
                hasAdaptiveOverrideState = true,
                legacyPhotoOverlayMode = false,
            ),
        )
        // Realtime LiquidGlass / FrostedGlass continues honoring Stats adaptive photo-wall override
        assertEquals(
            Pair(1f, 1f),
            com.squartor.reader.ui.glass.resolveDockEffectiveSurfacePolarity(
                appIsLight = true,
                usesRealtimeBackdrop = true,
                adaptiveSurfaceOverride = false,
                hasAdaptiveOverrideState = true,
                legacyPhotoOverlayMode = false,
            ),
        )

        val lightPalette = ReadingStyle(
            appTheme = AppThemeId.blue,
            surfaceMaterialMode = com.squartor.reader.model.SurfaceMaterialMode.cleanMinimal,
        ).resolvePalette(isLight = true)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(surfaceMaterialMode = com.squartor.reader.model.SurfaceMaterialMode.cleanMinimal),
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.cleanMinimal,
                LocalVitroBackdrop provides null,
            ) {
                Box(modifier = Modifier.width(412.dp)) {
                    LiquidNavigationDock(
                        selectedIndex = 2,
                        palette = lightPalette,
                        hidden = false,
                        onSelected = {},
                        adaptiveSurfaceIsLightOverride = false,
                        adaptivePhotoOverlayMode = true,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("统计").onFirst().assertIsDisplayed()
    }

    @Test
    fun audiobookScrollCompactMode_compactsDockToSingleOrbAndSynchronizesMiniBar() {
        val book = sampleBooks().first()
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        val compactState = com.squartor.reader.ui.reader.AudiobookDockCompactState()
        var expandClicks = 0
        var togglePlayClicks = 0
        var stopClicks = 0
        compactState.isAudiobookMiniVisibleState.value = true
        compactState.onExpandFromCompactOrb = {
            expandClicks++
            compactState.isCompactRequestedState.value = false
        }
        val playbackState = com.squartor.reader.data.AudiobookPlaybackState(
            active = true,
            isPlaying = true,
            hasStartedPlayback = true,
            book = book,
            chapterIndex = 0,
            chapterTitle = "第一章 旅途启程",
            chapterCount = 12,
            sentences = listOf(
                com.squartor.reader.data.AudiobookSentence(0, "第一句轻小说开篇。", 0, 9),
                com.squartor.reader.data.AudiobookSentence(1, "第二句星光洒落。", 9, 17),
            ),
            sentenceIndex = 0,
        )

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                LocalVitroBackdrop provides backdrop,
                com.squartor.reader.ui.reader.LocalAudiobookDockCompactState provides compactState,
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    LiquidNavigationDock(
                        selectedIndex = 1,
                        palette = palette,
                        hidden = false,
                        onSelected = {},
                        contextualAction = DockContextualAction(
                            icon = Icons.Rounded.Add,
                            contentDescription = "添加书籍",
                            onClick = {},
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                    )
                    com.squartor.reader.ui.reader.GlobalAudiobookMiniBar(
                        visible = true,
                        state = playbackState,
                        palette = palette,
                        onExpandPlayer = {},
                        onTogglePlayPause = { togglePlayClicks++ },
                        onStop = { stopClicks++ },
                        backdrop = backdrop,
                        compactProgressProvider = { compactState.compactProgressState.floatValue },
                        dockBottom = 28.dp,
                        hasRightContextualOrb = true,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("书架").assertCountEquals(2)
        composeRule.onNodeWithText("第一章 旅途启程").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("暂停听书").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, togglePlayClicks)
        composeRule.onNodeWithContentDescription("停止听书").assertIsDisplayed()

        // Scroll down triggers single-row compact mode: [CurrentTabOrb] [AudiobookMiniCapsule] [+]
        composeRule.runOnIdle { compactState.isCompactRequestedState.value = true }
        composeRule.mainClock.advanceTimeBy(750L)
        composeRule.waitForIdle()
        assertTrue(
            "Expected dock compaction progress >= 0.95, got ${compactState.compactProgressState.floatValue}",
            compactState.compactProgressState.floatValue >= 0.95f,
        )
        composeRule.onNodeWithText("第一章 旅途启程").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("添加书籍").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("展开导航栏").assertIsDisplayed().performClick()

        // Tapping [CurrentTabOrb] expands Dock cleanly back to all 4 tabs
        composeRule.mainClock.advanceTimeBy(750L)
        composeRule.waitForIdle()
        assertEquals(1, expandClicks)
        assertTrue(
            "Expected dock compaction progress <= 0.05 after expand, got ${compactState.compactProgressState.floatValue}",
            compactState.compactProgressState.floatValue <= 0.05f,
        )
        composeRule.onAllNodesWithText("书架").assertCountEquals(2)
        assertEquals(0, stopClicks)
    }

    @Test
    fun audiobookPlayerFullScreenOverlay_morphsCoverToLyricsAndOpensLiquidGlassPopovers() {
        val book = sampleBooks().first()
        val lightPalette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        val overlayVisibleState = mutableStateOf(true)
        val sourceCapsuleAlphaState = mutableFloatStateOf(1f)
        var togglePlayClicks = 0
        var collapseFinishedCount = 0
        var seekedSentence = -1
        var selectedRate = -1f
        var selectedTimerMins: Int? = -1
        var selectedTimerChapterEnd = false
        val playbackState = com.squartor.reader.data.AudiobookPlaybackState(
            active = true,
            isPlaying = false,
            hasStartedPlayback = true,
            book = book,
            chapterIndex = 0,
            chapterTitle = "第一章 风起之夜",
            chapterCount = 10,
            sentences = listOf(
                com.squartor.reader.data.AudiobookSentence(0, "第一句轻小说开篇。", 0, 9),
                com.squartor.reader.data.AudiobookSentence(1, "第二句星光洒落。", 9, 17),
                com.squartor.reader.data.AudiobookSentence(2, "第三句旅途启程。", 17, 25),
            ),
            sentenceIndex = 0,
            speechRate = 1.0f,
        )

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                LocalVitroBackdrop provides backdrop,
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    com.squartor.reader.ui.reader.AudiobookPlayerFullScreenOverlay(
                        visible = overlayVisibleState.value,
                        state = playbackState,
                        fallbackBook = book,
                        palette = lightPalette,
                        anchorBoundsInRoot = Rect(40f, 760f, 372f, 814f),
                        onCollapseMorphFinished = { collapseFinishedCount++ },
                        onMinimize = {},
                        onStopAndClose = {},
                        onTogglePlayPause = { togglePlayClicks++ },
                        onSkipSentence = {},
                        onSkipChapter = {},
                        onSeekSentence = { seekedSentence = it },
                        onSetSpeechRate = { selectedRate = it },
                        onSetSleepTimer = { mins, chEnd ->
                            selectedTimerMins = mins
                            selectedTimerChapterEnd = chEnd
                        },
                        onSelectVoice = {},
                        onSetFollowHighlight = {},
                        sourceCapsuleAlphaState = sourceCapsuleAlphaState,
                        backdrop = backdrop,
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(750L)
        composeRule.waitForIdle()

        // Atomic Frame-0 source hide keeps sourceCapsuleAlphaState at exact 0f while expanded
        assertEquals(0f, sourceCapsuleAlphaState.floatValue, 0.001f)

        // Cover mode displays active sentence preview and frameless bottom controls
        composeRule.onNodeWithText("第一句轻小说开篇。").assertIsDisplayed()
        composeRule.onNodeWithText("1.0×").assertIsDisplayed()
        composeRule.onNodeWithText("词句").assertIsDisplayed()
        composeRule.onNodeWithText("定时").assertIsDisplayed()
        composeRule.onNodeWithText("音色").assertIsDisplayed()

        // Tapping large cover enters Lyrics mode cleanly and NEVER toggles play/pause
        composeRule.onNodeWithContentDescription("展开同步词句").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertEquals(0, togglePlayClicks)
        composeRule.onNodeWithText("第三句旅途启程。").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(2, seekedSentence)

        // Tapping compact top-left cover returns to Cover mode cleanly without toggling play/pause
        composeRule.onNodeWithContentDescription("返回封面视图").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertEquals(0, togglePlayClicks)
        composeRule.onNodeWithText("第一句轻小说开篇。").assertIsDisplayed()

        // Bottom `词句` button also toggles back to Lyrics mode
        composeRule.onNodeWithText("词句").performClick()
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("第三句旅途启程。").assertIsDisplayed()

        // Central transport button exclusively controls play/pause
        composeRule.onNodeWithContentDescription("继续听书").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, togglePlayClicks)

        // Open Liquid Glass speed popover and select 1.5×
        composeRule.onNodeWithText("1.0×").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("朗读倍速").assertIsDisplayed()
        composeRule.onNodeWithText("1.5×").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1.5f, selectedRate, 0.001f)

        // Open Liquid Glass sleep timer popover and select 15 分钟
        composeRule.onNodeWithText("定时").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("定时停止").assertIsDisplayed()
        composeRule.onNodeWithText("15 分钟").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(15, selectedTimerMins)
        assertFalse(selectedTimerChapterEnd)

        // Collapsing overlay smoothly restores sourceCapsuleAlphaState to 1f and fires callback
        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot {
                overlayVisibleState.value = false
            }
        }
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.waitForIdle()
        assertEquals(1f, sourceCapsuleAlphaState.floatValue, 0.001f)
        assertEquals(1, collapseFinishedCount)
    }

    @Test
    fun audiobookPlayerFullScreenOverlay_readerStripOriginHandoffsCleanlyWithLiveBackdrop() {
        val book = sampleBooks().first()
        val lightPalette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        val overlayVisibleState = mutableStateOf(true)
        val sourceCapsuleAlphaState = mutableFloatStateOf(1f)
        var collapseFinishedCount = 0
        val idleReaderPlaybackState = com.squartor.reader.data.AudiobookPlaybackState(
            active = true,
            isPlaying = false,
            hasStartedPlayback = false,
            book = book,
            chapterIndex = 1,
            chapterTitle = "第二章 书页微光",
            chapterCount = 12,
            sentences = listOf(
                com.squartor.reader.data.AudiobookSentence(0, "安静翻开新的一页。", 0, 9),
            ),
            sentenceIndex = 0,
            speechRate = 1.0f,
        )

        composeRule.setContent {
            val readerBackdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
            ) {
                Box(modifier = Modifier.size(412.dp, 880.dp)) {
                    com.squartor.reader.ui.reader.AudiobookPlayerFullScreenOverlay(
                        visible = overlayVisibleState.value,
                        state = idleReaderPlaybackState,
                        fallbackBook = book,
                        palette = lightPalette,
                        anchorBoundsInRoot = Rect(24f, 800f, 388f, 854f),
                        onCollapseMorphFinished = { collapseFinishedCount++ },
                        onMinimize = {},
                        onStopAndClose = {},
                        onTogglePlayPause = {},
                        onSkipSentence = {},
                        onSkipChapter = {},
                        onSeekSentence = {},
                        onSetSpeechRate = {},
                        onSetSleepTimer = { _, _ -> },
                        onSelectVoice = {},
                        onSetFollowHighlight = {},
                        sourceCapsuleAlphaState = sourceCapsuleAlphaState,
                        backdrop = readerBackdrop,
                        originStyle = com.squartor.reader.ui.reader.AudiobookMorphOriginStyle.ReaderStrip,
                        originIsLight = true,
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(750L)
        composeRule.waitForIdle()
        assertEquals(0f, sourceCapsuleAlphaState.floatValue, 0.001f)
        composeRule.onNodeWithText("安静翻开新的一页。").assertIsDisplayed()

        composeRule.runOnIdle {
            Snapshot.withMutableSnapshot {
                overlayVisibleState.value = false
            }
        }
        composeRule.mainClock.advanceTimeBy(900L)
        composeRule.waitForIdle()
        assertEquals(1f, sourceCapsuleAlphaState.floatValue, 0.001f)
        assertEquals(1, collapseFinishedCount)
    }

    @Test
    fun navigationDock_tab2MorphsContextualOrbBetweenAddAndStatsDualWallSwitch() {
        val selectedTab = mutableIntStateOf(0)
        val statsHost = com.squartor.reader.ui.screens.StatsAdaptiveChromeHost()
        val palette = ReadingStyle(appTheme = AppThemeId.blue).resolvePalette(isLight = true)
        var addClicks = 0

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                LocalVitroBackdrop provides backdrop,
                com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost provides statsHost,
            ) {
                Box(modifier = Modifier.width(412.dp)) {
                    LiquidNavigationDock(
                        selectedIndex = 0,
                        selectedIndexState = selectedTab,
                        palette = palette,
                        hidden = false,
                        onSelected = { selectedTab.intValue = it },
                        contextualAction = DockContextualAction(
                            icon = Icons.Rounded.Add,
                            contentDescription = "添加书籍",
                            onClick = { addClicks++ },
                        ),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("添加书籍").assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(1, addClicks)
        assertEquals(0, statsHost.wallFlipTickState.intValue)

        // Switching to Tab 2 morphs the contextual orb smoothly from `+` into `⇄`
        composeRule.runOnIdle { selectedTab.intValue = 2 }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("添加书籍").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("切换至标注墙").assertIsDisplayed().performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(550L)
        composeRule.waitForIdle()
        assertEquals(com.squartor.reader.ui.screens.StatsWallFace.AnnotationsWall, statsHost.wallFaceState.value)
        assertEquals(1, statsHost.wallFlipTickState.intValue)
        assertEquals(1, addClicks)

        // Tapping `⇄` again flips cleanly back to PosterWall (via accessibility click action too)
        composeRule.onNodeWithContentDescription("切换至海报墙").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(550L)
        composeRule.waitForIdle()
        assertEquals(com.squartor.reader.ui.screens.StatsWallFace.PosterWall, statsHost.wallFaceState.value)
        assertEquals(2, statsHost.wallFlipTickState.intValue)
        assertEquals(1, addClicks)

        // Switching back to Tab 1 restores `+` orb smoothly
        composeRule.runOnIdle { selectedTab.intValue = 1 }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("添加书籍").assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals(2, addClicks)
    }

    @Test
    fun sharedTopChromeBar_tab2SyncsTitleBadgeAndExportActionForAnnotationsWall() {
        // 1. Verify photo-wall overlay weight drops strictly to 0f on AnnotationsWall or empty PosterWall (1:1 Shelf Liquid Glass sheen)
        assertEquals(0f, com.squartor.reader.resolveTab2PhotoWallOverlayWeight(tab2Weight = 1f, annotationsWallFraction = 1f), 0.0001f)
        assertEquals(1f, com.squartor.reader.resolveTab2PhotoWallOverlayWeight(tab2Weight = 1f, annotationsWallFraction = 0f, hasPosterWallContent = true), 0.0001f)
        assertEquals(0f, com.squartor.reader.resolveTab2PhotoWallOverlayWeight(tab2Weight = 1f, annotationsWallFraction = 0f, hasPosterWallContent = false), 0.0001f)
        assertEquals(0.25f, com.squartor.reader.resolveTab2PhotoWallOverlayWeight(tab2Weight = 0.5f, annotationsWallFraction = 0.5f, hasPosterWallContent = true), 0.0001f)
        assertEquals(0f, com.squartor.reader.resolveTab2PhotoWallOverlayWeight(tab2Weight = 0f, annotationsWallFraction = 0f), 0.0001f)

        // 2. Verify atomic title + badge pairing helper never mixes PosterWall duration with AnnotationsWall title
        val posterLabels = com.squartor.reader.resolveTab2TopLeftLabelState(
            isAnnotationsWall = false,
            periodLabel = "本周",
            durationShort = "48分钟",
            annotationsBadge = "12 条标注",
        )
        assertEquals("统计", posterLabels.title)
        assertEquals("本周", posterLabels.primaryBadge)
        assertEquals("· 48分钟", posterLabels.secondaryBadge)

        val annotLabels = com.squartor.reader.resolveTab2TopLeftLabelState(
            isAnnotationsWall = true,
            periodLabel = "本周",
            durationShort = "48分钟",
            annotationsBadge = "12 条标注",
        )
        assertEquals("标注", annotLabels.title)
        assertEquals("本周", annotLabels.primaryBadge)
        assertEquals("", annotLabels.secondaryBadge)

        val annotFallbackLabels = com.squartor.reader.resolveTab2TopLeftLabelState(
            isAnnotationsWall = true,
            periodLabel = "",
            durationShort = "48分钟",
            annotationsBadge = "",
        )
        assertEquals("标注", annotFallbackLabels.title)
        assertEquals("本周", annotFallbackLabels.primaryBadge)
        assertEquals("", annotFallbackLabels.secondaryBadge)

        // 3. Compose UI verification across both PosterWall <-> AnnotationsWall flip directions
        val selectedTab = mutableIntStateOf(2)
        val coordinator = TabTransitionCoordinator(initialTab = 2)
        val showStatsDetail = mutableStateOf(false)
        val showImportPage = mutableStateOf(false)
        val statsHost = com.squartor.reader.ui.screens.StatsAdaptiveChromeHost()
        var searchClicks = 0
        statsHost.annotationsSummaryBadgeState.value = "12 条 · 2 本书"
        val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
        val topHost = com.squartor.reader.SharedTopChromeHost().apply {
            tab2PeriodLabel = "本周"
            tab2DurationShort = "48分钟"
            tab2CanExport = true
            tab2AnnotationsActionItems = listOf(
                com.squartor.reader.ui.screens.ShelfActionPillItem(
                    key = "annot_search",
                    icon = androidx.compose.material.icons.Icons.Rounded.Search,
                    contentDescription = "搜索标注",
                    tint = palette.text,
                    onClick = { searchClicks++ },
                ),
                com.squartor.reader.ui.screens.ShelfActionPillItem(
                    key = "annot_sort",
                    icon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = "排序方式",
                    tint = palette.text,
                    onClick = {},
                ),
                com.squartor.reader.ui.screens.ShelfActionPillItem(
                    key = "annot_books",
                    icon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = "按书籍筛选",
                    tint = palette.text,
                    onClick = {},
                ),
            )
        }

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            LaunchedEffect(selectedTab, coordinator) {
                coordinator.driveTabSelection(selectedTabState = selectedTab)
            }
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                com.squartor.reader.ui.glass.LocalSurfaceMaterialMode provides com.squartor.reader.model.SurfaceMaterialMode.liquidGlass,
                LocalVitroBackdrop provides backdrop,
                com.squartor.reader.ui.screens.LocalStatsAdaptiveChromeHost provides statsHost,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    SharedTopChromeBar(
                        host = topHost,
                        selectedTabState = selectedTab,
                        palette = palette,
                        showStatsDetailState = showStatsDetail,
                        showImportPageState = showImportPage,
                        isTabPagerTransitioningState = coordinator.isTransitioningState,
                        transitionFromTabState = coordinator.fromTabState,
                        transitionToTabState = coordinator.toTabState,
                        transitionProgressState = coordinator.progress.asState(),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("统计").assertIsDisplayed()
        composeRule.onNodeWithText("本周").assertIsDisplayed()
        composeRule.onNodeWithText("按单本").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("展开阅读活跃与时间段").assertIsDisplayed()

        // Flip PosterWall -> AnnotationsWall: commit snapshot synchronously & step to 120ms mid-transition
        // (past 60ms exit & 50ms enter delay, before 190ms settle) to verify atomic switch with zero "标注"+"本周" mix
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.runOnIdle {
                Snapshot.withMutableSnapshot { statsHost.toggleWallFace() }
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeBy(120L)
            composeRule.waitForIdle()
            composeRule.onNodeWithText("标注").assertIsDisplayed()
            composeRule.onNodeWithText("本周").assertIsDisplayed()
            composeRule.onAllNodesWithText("12 条 · 2 本书").assertCountEquals(0)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("标注").assertIsDisplayed()
        composeRule.onNodeWithText("本周").assertIsDisplayed()
        // AnnotationsWall top-left capsule shows its own period selector chevron instead of PosterWall dashboard chevron
        composeRule.onAllNodesWithContentDescription("展开阅读活跃与时间段").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("切换标注时间范围").assertIsDisplayed()
        // Top-right capsule is unified 3-icon Shelf-style pill (no legacy '导出 MD' text pill)
        composeRule.onAllNodesWithText("导出 MD").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("排序方式").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("按书籍筛选").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("搜索标注").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, searchClicks)

        // Flip AnnotationsWall -> PosterWall: verify atomic reverse switch at 120ms mid-transition
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.runOnIdle {
                Snapshot.withMutableSnapshot { statsHost.toggleWallFace() }
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeBy(120L)
            composeRule.waitForIdle()
            composeRule.onNodeWithText("统计").assertIsDisplayed()
            composeRule.onNodeWithText("本周").assertIsDisplayed()
            composeRule.onAllNodesWithText("标注").assertCountEquals(0)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("统计").assertIsDisplayed()
        composeRule.onNodeWithText("本周").assertIsDisplayed()
        composeRule.onNodeWithText("按单本").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("展开阅读活跃与时间段").assertIsDisplayed()
    }
}
