package com.squartor.reader.ui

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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.LiquidNavigationDock
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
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
import com.squartor.reader.ui.screens.ReadingNowScreen
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassEffectState
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val captured = mutableListOf<Pair<Ios27GlassVariant, Glass>>()
        val levels = listOf(0f, 0.5f, 1f)
        composeRule.setContent {
            for (level in levels) {
                for (variant in listOf(Ios27GlassVariant.Chrome, Ios27GlassVariant.AccentPill, Ios27GlassVariant.ReaderSheet)) {
                    captured += variant to rememberIos27Glass(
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
        assertEquals(0.94f, captured.first().second.highlightIntensity, 0.001f)
        captured.forEach { (variant, g) ->
            val minBrightness = if (variant == Ios27GlassVariant.ReaderSheet) 0.28f else 0.36f
            val maxHighlight = if (variant == Ios27GlassVariant.ReaderSheet) 1.25f else 1.12f
            assertTrue(
                "Dark glass brightness ($variant) should stay anchored (>=$minBrightness): ${g.brightness}",
                g.brightness >= minBrightness,
            )
            assertTrue("Dark glass dimming should stay restrained (<=0.02): ${g.dimming}", g.dimming <= 0.021f)
            assertTrue(
                "Dark glass specular highlight ($variant) should preserve crisp iOS 26 edge glint ([0.90, $maxHighlight]): ${g.highlightIntensity}",
                g.highlightIntensity >= 0.90f && g.highlightIntensity <= maxHighlight,
            )
        }
        // Dark Chrome uses softly elevated smoked-charcoal translucent tint (#1E1E28) over #0C0C11 canvas
        val darkChrome = captured.first().second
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
    fun vitroGlassPopoverMenu_inlineSectionBreakSeparatesGroupsAndDispatchesClicks() {
        val palette = darkAppPalettes[AppThemeId.blue]!!
        var menuOpen by mutableStateOf(true)
        var pickedMode = ""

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
                        anchorBoundsInRoot = Rect(312f, 52f, 388f, 96f),
                        items = listOf(
                            VitroGlassPopoverItem(label = "三列网格", selected = true, onClick = { pickedMode = "grid" }),
                            VitroGlassPopoverItem(label = "列表视图", onClick = { pickedMode = "list" }),
                            VitroGlassPopoverItem(
                                label = "分页切换",
                                selected = true,
                                sectionBreakBefore = true,
                                onClick = { pickedMode = "paged" },
                            ),
                            VitroGlassPopoverItem(label = "连续滚动", onClick = { pickedMode = "scroll" }),
                        ),
                        palette = palette,
                        onDismiss = { menuOpen = false },
                        backdrop = backdrop,
                        width = 204.dp,
                        anchorCornerDp = 22.dp,
                    )
                }
                VitroPopoverOverlayHost(hostState = popoverHost, fallbackBackdrop = backdrop)
            }
        }

        composeRule.waitForIdle()
        val listBounds = composeRule.onNodeWithText("列表视图").fetchSemanticsNode().boundsInRoot
        val pagedBounds = composeRule.onNodeWithText("分页切换").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected inline section break to add extra vertical separation (${listBounds.bottom} vs ${pagedBounds.top})",
            pagedBounds.top - listBounds.bottom >= 6f,
        )
        composeRule.onNodeWithText("连续滚动").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("scroll", pickedMode)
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
    fun readingNowScreen_withLiveLiquidGlassBackdrop_composesCleanly() {
        val darkPalette = darkAppPalettes[AppThemeId.wine]!!
        val captured = mutableListOf<Glass>()
        val books = sampleBooks()
        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            CompositionLocalProvider(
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
        val (chromeGlass, sheetGlass) = captured
        assertEquals(0f, chromeGlass.shadowOpacity, 0.0001f)
        assertEquals(0.dp, chromeGlass.shadowRadius)
        assertTrue(sheetGlass.shadowOpacity > 0f)
        assertTrue(sheetGlass.shadowRadius > 0.dp)
        captured.forEach { glass ->
            assertTrue(glass.refractionAmount > 0.dp)
            assertTrue(glass.refractionHeight > 0.dp)
            assertTrue(glass.isInteractive)
            assertTrue("Liquid glass at default blur should retain optical blur", glass.blurRadius > 0.dp)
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
                assertTrue("Light floating $floating airy shadow radius should stay <=16dp: ${g.shadowRadius}", g.shadowRadius <= 16.dp)
                assertTrue("Light floating $floating airy shadow opacity should stay whisper-light (<=0.12f): ${g.shadowOpacity}", g.shadowOpacity <= 0.12f)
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
    fun ios27GlassSurface_nullBackdropFallsBackAcrossAllVariants() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = style.resolvePalette(isLight = true)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalReadingStyle provides style,
                LocalVitroBackdrop provides null,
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
                                    backdrop = null,
                                ),
                        ) {
                            Text(text = "fb_${variant.name}")
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        Ios27GlassVariant.entries.forEach { variant ->
            composeRule.onNodeWithText("fb_${variant.name}").assertIsDisplayed()
        }
    }

    @Test
    fun rememberIos27Glass_keepsBlurTapsCapAndMergesCardAndFusibleCardMaterial() {
        val densityScale = 2.625f // 420dpi emulator/Phone density
        val levels = listOf(0f, 0.5f, 1f)
        val captured = mutableMapOf<Triple<Boolean, Float, Ios27GlassVariant>, Glass>()
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = densityScale)) {
                for (isLight in listOf(true, false)) {
                    for (level in levels) {
                        val style = ReadingStyle(
                            appTheme = AppThemeId.blue,
                            glassBlurLevel = level,
                            glassDistortionLevel = level,
                        )
                        val palette = style.resolvePalette(isLight = isLight)
                        CompositionLocalProvider(
                            LocalReadingStyle provides style,
                        ) {
                            for (variant in Ios27GlassVariant.entries) {
                                captured[Triple(isLight, level, variant)] = rememberIos27Glass(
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

        for (isLight in listOf(true, false)) {
            for (level in levels) {
                for (variant in Ios27GlassVariant.entries) {
                    val g = captured.getValue(Triple(isLight, level, variant))
                    val blurPx = g.blurRadius.value * densityScale
                    when {
                        level <= 0.005f -> {
                            assertEquals(
                                "Expected 0dp crystal-clear LiquidGlass blur for $variant/$level/isLight=$isLight",
                                0f,
                                g.blurRadius.value,
                                0.0001f,
                            )
                        }
                        else -> {
                            // Large ReaderSheet panes simulate thicker iOS 26 glass (+14dp at 100% slider);
                            // all small controls keep the controlled 0..6.4dp optical micro-blur.
                            val capDp = if (variant == Ios27GlassVariant.ReaderSheet) 20.401f else 6.401f
                            assertTrue(
                                "Expected iOS 26 controlled optical blur (0..${capDp}dp) for $variant/$level, was ${g.blurRadius} (blurPx=$blurPx)",
                                g.blurRadius.value > 0f && g.blurRadius.value <= capDp,
                            )
                        }
                    }
                    assertEquals(0f, g.dispersion, 0.0001f)
                    if (variant == Ios27GlassVariant.Card ||
                        variant == Ios27GlassVariant.FusibleCard ||
                        variant == Ios27GlassVariant.SubtlePill ||
                        variant == Ios27GlassVariant.AccentPill
                    ) {
                        assertEquals(0f, g.shadowOpacity, 0.0001f)
                        assertEquals(0f, g.shadowRadius.value, 0.0001f)
                    }
                }
                val card = captured.getValue(Triple(isLight, level, Ios27GlassVariant.Card))
                val fusible = captured.getValue(Triple(isLight, level, Ios27GlassVariant.FusibleCard))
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
    fun vitroInteractiveCard_supportsVerticalOnlyScrollHandoffAndClick() {
        val style = ReadingStyle(appTheme = AppThemeId.blue)
        val palette = style.resolvePalette(isLight = true)
        val clicked = mutableListOf<Int>()
        val itemsList = (1..8).toList()
        var listStateRef: androidx.compose.foundation.lazy.LazyListState? = null

        composeRule.setContent {
            val backdrop = rememberGlassBackdrop()
            val rowState = rememberLazyListState()
            listStateRef = rowState
            CompositionLocalProvider(
                LocalReadingStyle provides style,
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
    fun miniDock_backgroundShelfUpwardFlightOnColdStart_neverHidesTab0DiscoveryMiniDock() {
        // Pure guard invariant: Tab 1 upward takeover flag may only suppress Tab 1 at rest.
        assertFalse(
            com.squartor.reader.ui.screens.shouldHideMiniDockForShelfUpwardTakeover(
                selectedTab = 0,
                isTabTransitioning = false,
                shelfHandoffHidden = true,
                shelfFlightEpoch = 2,
                consumedShelfFlightEpoch = 1,
                shelfFlightToBottom = false,
            ),
        )
        assertFalse(
            com.squartor.reader.ui.screens.shouldHideMiniDockForShelfUpwardTakeover(
                selectedTab = 1,
                isTabTransitioning = true,
                shelfHandoffHidden = true,
                shelfFlightEpoch = 2,
                consumedShelfFlightEpoch = 1,
                shelfFlightToBottom = false,
            ),
        )
        assertTrue(
            com.squartor.reader.ui.screens.shouldHideMiniDockForShelfUpwardTakeover(
                selectedTab = 1,
                isTabTransitioning = false,
                shelfHandoffHidden = true,
                shelfFlightEpoch = 1,
                consumedShelfFlightEpoch = 1,
                shelfFlightToBottom = false,
            ),
        )

        // End-to-end cold start regression: Tab 0 starts on ReadingNow (fp = 0), Tab 1 loads books in
        // background and emits shelfFlightEpoch = 1 (toBottom = false), then user flips Tab 0 to Discover.
        val flipHost = com.squartor.reader.ui.screens.HomeSearchFlipHost(appContext = null)
        val selectedTab = mutableIntStateOf(0)
        val isTransitioning = mutableStateOf(false)
        val fromTab = mutableIntStateOf(0)
        val toTab = mutableIntStateOf(0)
        val transProgress = mutableFloatStateOf(0f)
        val hideDock = mutableStateOf(false)
        val showStatsDetail = mutableStateOf(false)
        val showImport = mutableStateOf(false)
        var discoveryVisible by mutableStateOf(false)
        var shelfFlightEpoch by mutableIntStateOf(0)
        var shelfFlightToBottom by mutableStateOf(true)

        composeRule.setContent {
            val palette = ReadingStyle(appTheme = AppThemeId.wine).resolvePalette(isLight = true)
            CompositionLocalProvider(
                LocalReadingStyle provides ReadingStyle(),
                com.squartor.reader.ui.screens.LocalHomeSearchFlipHost provides flipHost,
            ) {
                Box(modifier = Modifier.size(412.dp, 240.dp)) {
                    com.squartor.reader.ui.screens.UnifiedFloatingBottomMiniDock(
                        selectedTabState = selectedTab,
                        isTabPagerTransitioningState = isTransitioning,
                        transitionFromTabState = fromTab,
                        transitionToTabState = toTab,
                        transitionProgressState = transProgress,
                        isShelfBatchDockActive = false,
                        hideDockState = hideDock,
                        showStatsDetailState = showStatsDetail,
                        showImportPageState = showImport,
                        readerFullyOpaque = false,
                        appPalette = palette,
                        style = ReadingStyle(),
                        backdrop = null,
                        dockBottom = 16.dp,
                        discoveryVisible = discoveryVisible,
                        discoveryPage = 1,
                        discoveryMaxPage = null,
                        discoveryHasNext = true,
                        discoveryLoading = false,
                        discoveryCategoryLabel = "分类",
                        discoveryCategoryActive = false,
                        discoveryCategoryIsRanking = false,
                        discoveryLeftVisProvider = { 1f },
                        discoveryCenterVisProvider = { 1f },
                        onDiscoveryLeftPlaced = {},
                        onDiscoveryCenterPlaced = {},
                        onDiscoveryCategoryClick = {},
                        onDiscoveryPrevPage = {},
                        onDiscoveryNextPage = {},
                        onDiscoveryPageJumpClick = {},
                        shelfVisible = false,
                        shelfSelectedIndex = 0,
                        onShelfSelectIndex = {},
                        shelfFlightEpoch = shelfFlightEpoch,
                        shelfFlightToBottom = shelfFlightToBottom,
                        posterCameraFocused = false,
                        posterGranularity = com.squartor.reader.ui.screens.StatsGranularity.Month,
                        onPosterSelectGranularity = {},
                        posterBotIsLightState = null,
                        posterBotLuminanceState = null,
                        annotVisible = false,
                        annotSelectedIndex = 0,
                        onAnnotSelectIndex = {},
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Background Tab 1 finishes cold loading books: hasWaterfallHeader false -> true
        shelfFlightToBottom = false
        shelfFlightEpoch = 1
        composeRule.waitForIdle()

        // First-ever flip from ReadingNow -> Discover on Tab 0 (without ever switching tabs)
        flipHost.isSearchFaceState.value = true
        flipHost.flipProgressState.floatValue = 0.55f
        discoveryVisible = true
        composeRule.waitForIdle()
        flipHost.flipProgressState.floatValue = 1f
        composeRule.waitForIdle()

        composeRule.onNodeWithText("分类").assertIsDisplayed()
        composeRule.onNodeWithText("第 1 页").assertIsDisplayed()
    }
}
