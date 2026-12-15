package com.squartor.reader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.squartor.reader.SharedTopChromeBar
import com.squartor.reader.TabTransitionCoordinator
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.darkAppPalettes
import com.squartor.reader.ui.glass.DockContextualAction
import com.squartor.reader.ui.glass.LiquidNavigationDock
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.LocalVitroPopoverHost
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.VitroPopoverOverlayHost
import com.squartor.reader.ui.glass.rememberVitroPopoverHostState
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h900dp")
class GlassDockComposePart2Test {

    @get:Rule
    val composeRule = createComposeRule()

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

        // Switching to Tab 1 Shelf morphs cleanly to compact `• 书架 ⌄` (shelf name moved to straddling capsule)
        composeRule.runOnIdle { selectedTab.intValue = 1 }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("书架").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("切换书架").assertIsDisplayed()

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
            annotFilterLabel = "划线",
        )
        assertEquals("标注", annotLabels.title)
        assertEquals("划线", annotLabels.primaryBadge)
        assertEquals("", annotLabels.secondaryBadge)

        val annotFallbackLabels = com.squartor.reader.resolveTab2TopLeftLabelState(
            isAnnotationsWall = true,
            periodLabel = "",
            durationShort = "48分钟",
            annotationsBadge = "",
        )
        assertEquals("标注", annotFallbackLabels.title)
        assertEquals("全部", annotFallbackLabels.primaryBadge)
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
            composeRule.onNodeWithText("全部").assertIsDisplayed()
            composeRule.onAllNodesWithText("12 条 · 2 本书").assertCountEquals(0)
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("标注").assertIsDisplayed()
        composeRule.onNodeWithText("全部").assertIsDisplayed()
        // AnnotationsWall top-left capsule shows its own category filter chevron (`全部 / 书签 / 划线 / 想法`)
        composeRule.onAllNodesWithContentDescription("展开阅读活跃与时间段").assertCountEquals(0)
        composeRule.onNodeWithContentDescription("切换标注分类").assertIsDisplayed()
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
