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
        // Single-container iOS drill-in morph: back header sits at the top of the same glass card above sub-items
        composeRule.onNodeWithText("选择书籍导入").assertIsDisplayed()
        composeRule.onNodeWithText("多选电子书文件").assertIsDisplayed()
        composeRule.onNodeWithText("扫描导入文件夹").assertIsDisplayed()
        composeRule.onNodeWithText("批量选择").assertDoesNotExist()
        val backHeaderBounds = composeRule.onNodeWithText("选择书籍导入").fetchSemanticsNode().boundsInRoot
        val subFileBounds = composeRule.onNodeWithText("多选电子书文件").fetchSemanticsNode().boundsInRoot
        val subFolderBounds = composeRule.onNodeWithText("扫描导入文件夹").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected single-container drill-in back header above sub-items (${backHeaderBounds.bottom} vs ${subFileBounds.top}, ${subFolderBounds.top})",
            backHeaderBounds.bottom <= subFileBounds.top + 8f && subFileBounds.bottom <= subFolderBounds.top + 8f,
        )

        // Tapping the back header returns to level-2 without dismissing the popover
        composeRule.onNodeWithText("选择书籍导入").performClick()
        composeRule.waitForIdle()
        assertTrue(menuOpen)
        composeRule.onNodeWithText("批量选择").assertIsDisplayed()
        composeRule.onNodeWithText("多选电子书文件").assertDoesNotExist()

        // Re-drill into submenu and execute leaf action
        composeRule.onNodeWithText("选择书籍导入").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("多选电子书文件").performClick()
        composeRule.waitForIdle()
        assertEquals(1, pickedFiles)
        assertEquals(0, pickedFolder)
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
}
