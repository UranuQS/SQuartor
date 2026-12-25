package com.squartor.reader.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorGlassTier
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorZLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated architecture & design-system guardrails ensuring business screens (`ui/screens`)
 * and reader modules (`ui/reader`) stay strictly isolated behind `ui/glass` primitives and
 * remain 1:1 consistent with root `DESIGN.md` and `SquartorDesignTokens`.
 */
class GlassArchitectureGuardrailTest {

    private val nonGlassRuntimeShaderAllowlist = setOf(
        "MangaUpscaleShader.kt",
        "MangaLoupeOverlay.kt",
        "ReadingNowBackdrop.kt",
        "ShelfAdaptiveHeader.kt",
    )

    private fun resolveMainKotlinRoot(): File {
        val candidates = listOf(
            File("src/main/kotlin/com/squartor/reader"),
            File("app/src/main/kotlin/com/squartor/reader"),
            File("android/app/src/main/kotlin/com/squartor/reader"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate main kotlin root from ${File(".").absolutePath}")
    }

    private fun resolveRepoRoot(): File {
        var cursor: File? = resolveMainKotlinRoot().canonicalFile
        while (cursor != null) {
            if (File(cursor, "DESIGN.md").isFile && File(cursor, "README.md").isFile) {
                return cursor
            }
            cursor = cursor.parentFile
        }
        error("Could not locate repository root containing DESIGN.md and README.md")
    }

    private fun businessKotlinFiles(): List<File> {
        val root = resolveMainKotlinRoot()
        return listOf("ui/screens", "ui/reader").flatMap { sub ->
            File(root, sub).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }
    }

    private fun allMainKotlinFiles(): List<File> {
        val root = resolveMainKotlinRoot()
        return root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    @Test
    fun businessModules_mustNotReferenceVitroOrKyantDirectly() {
        val violations = mutableListOf<String>()
        for (file in businessKotlinFiles()) {
            file.readLines().forEachIndexed { idx, line ->
                if (line.contains("io.github.itshedimisawi.vitro") || line.contains("com.kyant.backdrop")) {
                    violations += "${file.name}:${idx + 1}: ${line.trim()}"
                }
            }
        }
        assertTrue(
            "Direct Vitro/Kyant references are forbidden in ui/screens and ui/reader (use ui/glass facade & 5 primitives):\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun businessModules_mustNotIntroduceGlassRuntimeShaderOrHandRolledDockRubberBand() {
        val violations = mutableListOf<String>()
        val rubberBandRegex = Regex("""\bdockRubberBand\b""")
        for (file in businessKotlinFiles()) {
            val isAllowlistedShader = file.name in nonGlassRuntimeShaderAllowlist
            file.readLines().forEachIndexed { idx, line ->
                if (!isAllowlistedShader && line.contains("android.graphics.RuntimeShader")) {
                    violations += "${file.name}:${idx + 1}: unexpected RuntimeShader import (seal glass shaders in ui/glass)"
                }
                if (rubberBandRegex.containsMatchIn(line)) {
                    violations += "${file.name}:${idx + 1}: hand-rolled dockRubberBand forbidden (use LiquidGlassOrb/LiquidGlassCapsule)"
                }
            }
        }
        assertTrue(
            "Forbidden low-level shader or hand-rolled drag math in ui/screens / ui/reader:\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun mainSources_mustNotReintroduceDeprecatedPowerSaveOrSurfaceMaterialMode() {
        val root = resolveMainKotlinRoot()
        val forbidden = Regex("""\b(LocalPowerSaveMode|LocalSurfaceMaterialMode|SurfaceMaterialMode)\b""")
        val violations = mutableListOf<String>()
        for (file in allMainKotlinFiles()) {
            file.readLines().forEachIndexed { idx, line ->
                if (forbidden.containsMatchIn(line)) {
                    violations += "${file.relativeTo(root)}:${idx + 1}: ${line.trim()}"
                }
            }
        }
        assertTrue(
            "Deprecated power-save or multi-tier material branches must not be reintroduced:\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun readerMorphingSheetHost_retainsLargeSheetModeLowInertiaCollapseRebound() {
        val hostFile = File(resolveMainKotlinRoot(), "ui/reader/ReaderMorphingSheetHost.kt")
        assertTrue("ReaderMorphingSheetHost.kt must exist", hostFile.isFile)
        val content = hostFile.readText()
        assertTrue(
            "ReaderMorphingSheetHost must preserve largeSheetMode collapse rebound curve",
            content.contains("largeSheetMode ="),
        )
    }

    @Test
    fun legacyStatsChromeBottomCapsules_remainsDeleted() {
        val legacyFile = File(resolveMainKotlinRoot(), "ui/screens/StatsChromeBottomCapsules.kt")
        assertTrue(
            "StatsChromeBottomCapsules.kt must stay deleted in favor of ui/glass/LiquidGlassSegmentedDock.kt",
            !legacyFile.exists(),
        )
    }

    @Test
    fun businessModules_mustNotIntroduceMaterialAlertDialogOrRawModalDialogs() {
        val violations = mutableListOf<String>()
        val forbiddenModalRegex = Regex("""\b(AlertDialog|ModalBottomSheet|Dialog)\s*\(""")
        for (file in businessKotlinFiles()) {
            file.readLines().forEachIndexed { idx, line ->
                if (forbiddenModalRegex.containsMatchIn(line)) {
                    violations += "${file.name}:${idx + 1}: ${line.trim()}"
                }
            }
        }
        assertTrue(
            "Centered Material AlertDialog / raw Dialog / ModalBottomSheet are forbidden in ui/screens and ui/reader (use LiquidGlassSheet / LiquidGlassPopover):\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun mainSources_mustNotHardcodeOpaqueGlassSheetsOrInwardGlassPressScale() {
        val root = resolveMainKotlinRoot()
        val opaqueSheetRegex = Regex("""\bpreferOpaqueIosSheet\s*=\s*true\b""")
        val inwardGlassPressRegex = Regex("""\bpressScaleTarget\s*=\s*0\.\d+f?\b""")
        val violations = mutableListOf<String>()
        for (file in allMainKotlinFiles()) {
            file.readLines().forEachIndexed { idx, line ->
                if (opaqueSheetRegex.containsMatchIn(line)) {
                    violations += "${file.relativeTo(root)}:${idx + 1}: preferOpaqueIosSheet = true forbidden (use real LiquidGlassSheet backdrop)"
                }
                if (inwardGlassPressRegex.containsMatchIn(line)) {
                    violations += "${file.relativeTo(root)}:${idx + 1}: inward pressScaleTarget < 1f forbidden on Liquid Glass controls"
                }
            }
        }
        assertTrue(
            "Opaque sheet overrides or inward-shrinking Liquid Glass press scales are forbidden:\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun businessScreens_mustNotWipePreBlurredBackdropsOrBypassAgslWithLegacyInteractiveGlass() {
        val screensDir = File(resolveMainKotlinRoot(), "ui/screens")
        val wipeRegex = Regex("""LocalPreBlurredVitroBackdrops\s+provides\s+emptyList\s*\(\s*\)""")
        val legacyInteractiveRegex = Regex("""\bisInteractive\s*=\s*true\b""")
        val violations = mutableListOf<String>()
        screensDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                if (wipeRegex.containsMatchIn(line)) {
                    violations += "${file.name}:${idx + 1}: wiping LocalPreBlurredVitroBackdrops forces controls off Single-Pass AGSL"
                }
                if (legacyInteractiveRegex.containsMatchIn(line)) {
                    violations += "${file.name}:${idx + 1}: isInteractive = true bypasses Single-Pass AGSL (use LiquidGlassOrb / vitroInteractiveCard)"
                }
            }
        }
        assertTrue(
            "Pre-blur wiping or legacy MotionStretch glass bypasses are forbidden in ui/screens:\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )

        val requiredPreBlurSubpages = listOf(
            "RecentReadingFullScreenPage.kt",
            "OnlineComicDetailPage.kt",
            "SettingsBentoAndScaffold.kt",
            "ImportBooksScreen.kt",
            "StatsAnnotationsZoomModal.kt",
            "StatsAnnotationsWall.kt",
        )
        for (name in requiredPreBlurSubpages) {
            val content = File(screensDir, name).readText()
            assertTrue(
                "$name must wire rememberSubpageGlassPreBlurBundle for Single-Pass AGSL parity",
                content.contains("rememberSubpageGlassPreBlurBundle"),
            )
        }
        assertTrue(
            "SettingsAboutSubPage.kt must delegate to SubPageScaffold for Single-Pass AGSL parity",
            File(screensDir, "SettingsAboutSubPage.kt").readText().contains("SubPageScaffold("),
        )
    }

    @Test
    fun designSystemFiles_existAndEliminateRetiredWholePage3DFlipFossils() {
        val repoRoot = resolveRepoRoot()
        val requiredFiles = listOf(
            "DESIGN.md",
            "docs/UI_DESIGN_SPEC.md",
            "docs/design-references/ios26/INDEX.md",
            "docs/design-references/patterns/glass-and-hwui.md",
            "docs/design-references/patterns/motion-and-back.md",
            "docs/design-references/patterns/screens-and-reader.md",
            "android/app/src/main/kotlin/com/squartor/reader/ui/theme/SquartorDesignTokens.kt",
        )
        for (rel in requiredFiles) {
            assertTrue("Required design system file missing: $rel", File(repoRoot, rel).isFile)
        }
        val agentsFile = File(repoRoot, "AGENTS.md")
        if (agentsFile.isFile) {
            val agentsText = agentsFile.readText()
            assertFalse("AGENTS.md must not retain retired skipFor3DFlip reference", agentsText.contains("skipFor3DFlip"))
            assertFalse("AGENTS.md must not describe retired 3D 翻转 transitions", agentsText.contains("3D 翻转"))
        }
        val designText = File(repoRoot, "DESIGN.md").readText()
        val screensText = File(repoRoot, "docs/design-references/patterns/screens-and-reader.md").readText()
        assertFalse("DESIGN.md must not describe retired 3D 翻转背面", designText.contains("3D 翻转背面"))
        assertTrue(
            "screens-and-reader.md must codify Settings Option B (PredictiveBackSubpageHost horizontal iOS Push)",
            screensText.contains("方案 B") && screensText.contains("PredictiveBackSubpageHost"),
        )
    }

    @Test
    fun designMdYaml_matchesKotlinDesignTokensOneToOne() {
        val repoRoot = resolveRepoRoot()
        val designText = File(repoRoot, "DESIGN.md").readText()
        val yamlMatch = Regex("""(?s)^---\R(.*?)\R---""").find(designText)
            ?: error("DESIGN.md must start with YAML front-matter delimited by ---")
        val yaml = yamlMatch.groupValues[1]

        fun yamlSection(section: String): String {
            val match = Regex("""(?ms)^${Regex.escape(section)}:\s*\R((?:[ \t]+.*\R?)*)""").find(yaml)
                ?: error("Missing YAML section '$section' in DESIGN.md front-matter")
            return match.groupValues[1]
        }

        fun yamlFloat(section: String, key: String): Float {
            val block = yamlSection(section)
            val match = Regex("""(?m)^\s*${Regex.escape(key)}:\s*([0-9]+(?:\.[0-9]+)?)\s*$""").find(block)
                ?: error("Missing YAML scalar key '$section.$key' in DESIGN.md front-matter")
            return match.groupValues[1].toFloat()
        }

        assertEquals(SquartorSpacing.ScreenHorizontal.value, yamlFloat("spacing_dp", "screen_horizontal"), 0.001f)
        assertEquals(SquartorSpacing.SectionGap.value, yamlFloat("spacing_dp", "section_gap"), 0.001f)
        assertEquals(SquartorSpacing.GridColumnGap.value, yamlFloat("spacing_dp", "grid_column_gap"), 0.001f)
        assertEquals(SquartorDimensions.TopBarHeight.value, yamlFloat("dimensions_dp", "top_bar"), 0.001f)
        assertEquals(SquartorDimensions.TopBarOffset.value, yamlFloat("dimensions_dp", "top_bar_offset"), 0.001f)
        assertEquals(SquartorDimensions.MiniDockHeight.value, yamlFloat("dimensions_dp", "mini_dock"), 0.001f)
        assertEquals(SquartorDimensions.MainDockHeight.value, yamlFloat("dimensions_dp", "main_dock"), 0.001f)
        assertEquals(SquartorDimensions.SystemEdgeReserve.value, yamlFloat("dimensions_dp", "system_edge_reserve"), 0.001f)

        val expectedZLayers = linkedMapOf(
            "content_base" to SquartorZLayer.ContentBase,
            "series_inner" to SquartorZLayer.SeriesInner,
            "subpage" to SquartorZLayer.Subpage,
            "reader_footnote" to SquartorZLayer.ReaderFootnote,
            "online_detail" to SquartorZLayer.OnlineDetail,
            "reader_hero_book" to SquartorZLayer.ReaderHeroBook,
            "main_dock" to SquartorZLayer.MainDock,
            "folder_import" to SquartorZLayer.FolderImport,
            "annotation_zoom" to SquartorZLayer.AnnotationZoom,
            "popover" to SquartorZLayer.Popover,
            "popover_confirm" to SquartorZLayer.PopoverConfirm,
            "popover_prompt" to SquartorZLayer.PopoverPrompt,
            "reader_hero_annotation" to SquartorZLayer.ReaderHeroAnnotation,
            "audiobook_mini_bar" to SquartorZLayer.AudiobookMiniBar,
            "detail_sheet" to SquartorZLayer.DetailSheet,
            "root_modal" to SquartorZLayer.RootModal,
            "reader_detail_overlay" to SquartorZLayer.ReaderDetailOverlay,
            "audiobook_full_screen" to SquartorZLayer.AudiobookFullScreen,
            "perf_hud" to SquartorZLayer.PerfHud,
            "theme_reveal_prewarm" to SquartorZLayer.ThemeRevealPrewarm,
        )
        for ((yamlKey, tokenValue) in expectedZLayers) {
            assertEquals(
                "DESIGN.md YAML z_layers.$yamlKey drifted from SquartorZLayer",
                tokenValue,
                yamlFloat("z_layers", yamlKey),
                0.001f,
            )
        }
        assertTrue(
            "DESIGN.md YAML hero_close must encode close_visibility_threshold: 0.0005",
            yaml.contains("close_visibility_threshold: 0.0005"),
        )
        assertTrue(
            "DESIGN.md YAML motion_springs must encode unified dock_retreat contract (420 down / 220 0.92 up / 0.62 rise)",
            yaml.contains("dock_retreat:") &&
                yaml.contains("down_stiffness: 420") &&
                yaml.contains("up_stiffness: 220") &&
                yaml.contains("up_damping: 0.92") &&
                yaml.contains("rise_depth_threshold: 0.62"),
        )
    }

    @Test
    fun designTokens_matchCanonicalGeometryAndZLayerOrdering() {
        assertEquals(16.dp, SquartorSpacing.ScreenHorizontal)
        assertEquals(44.dp, SquartorDimensions.TopBarHeight)
        assertEquals(SquartorDimensions.TopBarHeight, SquartorDimensions.MiniDockHeight)
        assertEquals(SquartorDimensions.MiniDockHeight, SquartorGlassTier.BatchMultiSelectDock.height)
        assertEquals(Ios27GlassVariant.Chrome, SquartorGlassTier.TopBarOrb.glassVariant)
        assertEquals(Ios27GlassVariant.ReaderSheet, SquartorGlassTier.BottomSheet.glassVariant)
        assertEquals(16.dp, SquartorGlassTier.TopBarOrb.maxPull)
        assertTrue(SquartorGlassTier.TopBarOrb.adaptivePressPuff)
        assertTrue(SquartorMotion.HeroCloseVisibilityThreshold <= 0.0005f)
        for (tier in SquartorGlassTier.entries) {
            assertTrue(
                "Liquid Glass tier ${tier.name} must never press-shrink inward (maxPressScale=${tier.maxPressScale})",
                tier.maxPressScale >= 1f,
            )
        }
        assertEquals(20.dp, SquartorRadius.concentricInner(SquartorRadius.BottomSheet, 10.dp))
        assertEquals(8.dp, SquartorRadius.concentricInner(10.dp, 6.dp))

        val zStack = listOf(
            SquartorZLayer.ContentBase,
            SquartorZLayer.SeriesInner,
            SquartorZLayer.Subpage,
            SquartorZLayer.ReaderFootnote,
            SquartorZLayer.OnlineDetail,
            SquartorZLayer.ReaderHeroBook,
            SquartorZLayer.MainDock,
            SquartorZLayer.FolderImport,
            SquartorZLayer.AnnotationZoom,
            SquartorZLayer.Popover,
            SquartorZLayer.PopoverConfirm,
            SquartorZLayer.PopoverPrompt,
            SquartorZLayer.ReaderHeroAnnotation,
            SquartorZLayer.AudiobookMiniBar,
            SquartorZLayer.DetailSheet,
            SquartorZLayer.RootModal,
            SquartorZLayer.ReaderDetailOverlay,
            SquartorZLayer.AudiobookFullScreen,
            SquartorZLayer.PerfHud,
            SquartorZLayer.ThemeRevealPrewarm,
        )
        for (i in 0 until zStack.lastIndex) {
            assertTrue(
                "SquartorZLayer must stay strictly ascending at index $i (${zStack[i]} >= ${zStack[i + 1]})",
                zStack[i] < zStack[i + 1],
            )
        }
    }

    @Test
    fun heroDestinationSubpages_mustNotStampOriginHeroCoverPatchesIntoBackdrop() {
        val facadeSrc = File(resolveMainKotlinRoot(), "ui/glass/GlassBackdropFacade.kt").readText()
        assertTrue(
            "GlassBackdropFacade.subpageGlassSceneBackdrop must default useHeroPatchFreeze = false so Hero destination pages never stamp origin cover patches",
            facadeSrc.contains("useHeroPatchFreeze: Boolean = false"),
        )
        val detailSrc = File(resolveMainKotlinRoot(), "ui/screens/OnlineComicDetailPage.kt").readText()
        assertTrue(
            "OnlineComicDetailPage must explicitly disable useHeroPatchFreeze on detailPreBlurBundle",
            detailSrc.contains("useHeroPatchFreeze = false"),
        )
    }

    @Test
    fun productionSources_mustUseFramework7SquartorIconsAndAllFilledMainDockTabs() {
        val mainRoot = resolveMainKotlinRoot()
        val offenders = mutableListOf<String>()
        mainRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                if (text.contains("androidx.compose.material.icons") ||
                    Regex("""\bIcons\.(?:AutoMirrored\.)?(?:Rounded|Outlined|Filled|Default)\.""").containsMatchIn(text)
                ) {
                    offenders += file.relativeTo(mainRoot).path
                }
            }
        assertTrue(
            "Production sources must use Framework7 SquartorIcons instead of Material Icons, found: $offenders",
            offenders.isEmpty(),
        )
        assertEquals(4, defaultDockDestinations.size)
        for (dest in defaultDockDestinations) {
            assertEquals(
                "Main Dock tab '${dest.label}' must use iOS 26 all-filled icon parity (outlined == filled)",
                dest.filled,
                dest.outlined,
            )
        }
    }

    @Test
    fun uiFontAndSearchPredictiveBack_mustBeWiredEndToEnd() {
        val uiFontSrc = File(resolveMainKotlinRoot(), "ui/theme/SquartorUiFont.kt").readText()
        assertTrue(
            "SquartorUiFont must default to FontFamily.Default uniformly for Latin, digits, and CJK",
            uiFontSrc.contains("FontFamily.Default") &&
                !uiFontSrc.contains("R.font.inter_variable") &&
                !uiFontSrc.contains("InterVariableUiFontFamily"),
        )

        val mainShellSrc = File(resolveMainKotlinRoot(), "MainAppShell.kt").readText()
        assertTrue(
            "MainAppShell must wire Squartor MaterialTheme typography and LocalSquartorUiFontFamily so Settings and explicit TextStyle overrides inherit custom UI fonts",
            mainShellSrc.contains("rememberSquartorUiFontFamily") &&
                mainShellSrc.contains("typography = squartorTypography") &&
                mainShellSrc.contains("LocalSquartorUiFontFamily provides uiFontFamily"),
        )

        val tokensSrc = File(resolveMainKotlinRoot(), "ui/theme/SquartorDesignTokens.kt").readText()
        assertTrue(
            "SquartorTypography tokens must attach LocalSquartorUiFontFamily so Settings pages inherit custom UI fonts",
            tokensSrc.contains("LocalSquartorUiFontFamily.current"),
        )

        val searchFaceSrc = File(resolveMainKotlinRoot(), "ui/screens/ReadingNowOnlineComicSearchFace.kt").readText()
        val predictiveCount = Regex("""\bPredictiveBackHandler\s*\(""").findAll(searchFaceSrc).count()
        assertTrue(
            "ReadingNowOnlineComicSearchFace must wire PredictiveBackHandler for both Search Page and Search Detail (found $predictiveCount)",
            predictiveCount >= 2,
        )
    }

    @Test
    fun settingsOptionB_retiresCardMorphsAndUsesPredictiveBackSubpageHost() {
        val mainRoot = resolveMainKotlinRoot()
        val legacyMorphMentions = mutableListOf<String>()
        mainRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                if (text.contains("SettingsFastPropertyMorphOverlay") ||
                    text.contains("SettingsNestedChildMorphController")
                ) {
                    legacyMorphMentions += file.relativeTo(mainRoot).path
                }
            }
        assertTrue(
            "Retired Settings card-morph controllers must not appear in src/main/kotlin/, found: $legacyMorphMentions",
            legacyMorphMentions.isEmpty(),
        )

        val settingsHostFiles = listOf(
            "ui/screens/SettingsScreen.kt",
            "ui/screens/SettingsAboutSubPage.kt",
            "ui/screens/SettingsComicSourcesSubPage.kt",
        )
        for (rel in settingsHostFiles) {
            val text = File(mainRoot, rel).readText()
            assertTrue(
                "$rel must wire PredictiveBackSubpageHost (Settings Option B horizontal iOS Push)",
                text.contains("PredictiveBackSubpageHost("),
            )
        }
    }

    @Test
    fun settingsRedesign_retiresLegacyThemesCylindersAndDirectModals() {
        val mainRoot = resolveMainKotlinRoot()
        val retiredSymbols = listOf(
            "IosSettingsSection",
            "HyperOsUnifiedGlassSheet",
            "SettingsHeroTheme",
            "rememberSettingsAccentPalette",
            "SettingsAtmosphereGlowBitmapCache",
            "SettingsUnifiedGlassBackdropHost",
            "HyperOs3DStorageCylinder",
            "AboutLiquidMeshOrbsCanopy",
            "SettingsThemeAtmosphereGlow",
        )
        val retiredHits = mutableListOf<String>()
        allMainKotlinFiles().forEach { file ->
            val rel = file.relativeTo(mainRoot).path
            val text = file.readText()
            retiredSymbols.forEach { symbol ->
                if (text.contains(symbol)) {
                    retiredHits += "$rel: $symbol"
                }
            }
        }
        assertTrue(
            "Retired Settings legacy symbols must not appear in src/main/kotlin/:\n" +
                retiredHits.joinToString("\n"),
            retiredHits.isEmpty(),
        )

        val settingsBannedPatterns = listOf(
            ".glassPressable(",
            "InWindowVitroBottomSheet(",
            "InWindowVitroModal(",
            "BlendMode.DstIn",
        )
        val screensDir = File(mainRoot, "ui/screens")
        val settingsHits = mutableListOf<String>()
        screensDir.listFiles { f ->
            f.isFile && f.extension == "kt" && (f.name.startsWith("Settings") || f.name.startsWith("LegadoSourceLogin"))
        }.orEmpty().sortedBy { it.name }.forEach { file ->
            val text = file.readText()
            settingsBannedPatterns.forEach { pattern ->
                if (text.contains(pattern)) {
                    settingsHits += "${file.name}: $pattern"
                }
            }
        }
        assertTrue(
            "Settings files must use canonical LiquidGlassSheet and settingsSolidRowPressFeedback instead of legacy patterns:\n" +
                settingsHits.joinToString("\n"),
            settingsHits.isEmpty(),
        )

        val materialSpinnerHits = mutableListOf<String>()
        mainRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val text = file.readText()
            if (text.contains("import androidx.compose.material3.CircularProgressIndicator") ||
                text.contains("CircularProgressIndicator(")
            ) {
                materialSpinnerHits += file.relativeTo(mainRoot).path.replace('\\', '/')
            }
        }
        assertTrue(
            "Production code must use native iOS LiquidGlassActivityIndicator instead of Material CircularProgressIndicator:\n" +
                materialSpinnerHits.joinToString("\n"),
            materialSpinnerHits.isEmpty(),
        )
    }

    @Test
    fun popoverAnchorTint_usesCanonicalGlassHelpersAndZeroHandScaledMagicNumbers() {
        // 1. Mathematical parity with SinglePassAgslLiquidGlass tint-alpha attenuation.
        val sampleSolid = Color(0xFF6A5CC8)
        val resolvedOrb = resolveGlassOrbAnchorTint(sampleSolid)
        assertEquals(sampleSolid.red, resolvedOrb.red, 1e-3f)
        assertEquals(sampleSolid.green, resolvedOrb.green, 1e-3f)
        assertEquals(sampleSolid.blue, resolvedOrb.blue, 1e-3f)
        // Compose sRGB Color quantizes alpha to 8-bit (217 / 255 = 0.8509804f).
        assertEquals(AGSL_GLASS_TINT_ALPHA_SCALE, resolvedOrb.alpha, 0.005f)
        assertEquals(Color.Unspecified, resolveGlassOrbAnchorTint(Color.Unspecified))

        // 2. Enforce zero hand-written `* 0.85f` popover anchor-tint math or raw unscaled solid fills
        //    in ui/screens and ui/reader so dismiss handoff brightness jumps cannot recur.
        val mainRoot = resolveMainKotlinRoot()
        val handScaledAnchorRegex = Regex(
            """(ios27ChromeTint|ios27DockMilkyTintColor|solidAccentFill|AnchorTint)[\s\S]{0,200}\*\s*0\.85f""",
        )
        val rawSolidAccentAnchorRegex = Regex(
            """anchorTintOverride\s*=\s*[^,\n]*(solidAccentFill|resolveAppleSolidAccentFill)(?!\s*\))""",
        )
        val violations = mutableListOf<String>()
        listOf("ui/screens", "ui/reader").forEach { subDir ->
            File(mainRoot, subDir).listFiles { f -> f.isFile && f.extension == "kt" }
                .orEmpty()
                .sortedBy { it.name }
                .forEach { file ->
                    val text = file.readText()
                    if (handScaledAnchorRegex.containsMatchIn(text)) {
                        violations += "$subDir/${file.name}: hand-written `* 0.85f` anchor tint scaling (use resolveGlassOrbAnchorTint / resolveChromeAnchorTint)"
                    }
                    if (rawSolidAccentAnchorRegex.containsMatchIn(text)) {
                        violations += "$subDir/${file.name}: raw unscaled solidAccentFill passed to anchorTintOverride (wrap with resolveGlassOrbAnchorTint)"
                    }
                }
        }
        assertTrue(
            "Popover anchorTintOverride callers must use canonical ui/glass helpers instead of hand-scaled or unscaled tints:\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }
}
