package com.squartor.reader.ui.glass

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated Phase B3-4 architecture guardrails ensuring business screens (`ui/screens`) and reader
 * modules (`ui/reader`) stay strictly isolated behind `ui/glass` primitives and facade APIs.
 */
class GlassArchitectureGuardrailTest {

    private val nonGlassRuntimeShaderAllowlist = setOf(
        "MangaUpscaleShader.kt",
        "MangaLoupeOverlay.kt",
        "ReadingNowBackdrop.kt",
        "SettingsAboutCanopy.kt",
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

    private fun businessKotlinFiles(): List<File> {
        val root = resolveMainKotlinRoot()
        return listOf("ui/screens", "ui/reader").flatMap { sub ->
            File(root, sub).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        }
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
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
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
}
