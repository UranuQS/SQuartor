package com.squartor.reader.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.FontVariationAxis
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

private val customUiFontFamilyCache = ConcurrentHashMap<String, FontFamily>()

internal fun evictCachedUiFontFamily(path: String?) {
    val clean = path?.trim()?.takeIf { it.isNotEmpty() } ?: return
    val normalized = runCatching { File(clean).absolutePath }.getOrDefault(clean)
    val prefixes = listOf("$clean|", "$normalized|")
    customUiFontFamilyCache.keys.removeIf { key -> prefixes.any { key.startsWith(it) } }
}

/**
 * Resolves the active App UI [FontFamily]:
 * - When [appFontPath] is null/blank, returns [FontFamily.Default] so Latin letters, digits,
 *   punctuation, and CJK ideographs all follow the device system font uniformly.
 * - If [appFontPath] points to a managed multi-weight family directory, loads each weight file
 *   into its exact [FontWeight] slot (true multi-weight typography with zero fake-bold collapse).
 * - If [appFontPath] points to a single `.ttf`/`.otf`/`.ttc` file:
 *   - Variable fonts (`fvar` table with `wght` axis) register `100..900` optical weight slots;
 *   - Static single-weight fonts register ONLY their real weight slot so Compose's `FontSynthesis`
 *     can synthesize bold headings instead of flattening every weight to the same thickness.
 * - Falls back safely to [FontFamily.Default] if the file is unavailable or under Robolectric.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun rememberSquartorUiFontFamily(appFontPath: String?): FontFamily {
    val isRobolectric = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    val normalizedPath = appFontPath?.trim()?.takeIf { it.isNotEmpty() }
    return remember(normalizedPath, isRobolectric) {
        if (isRobolectric || normalizedPath == null) {
            FontFamily.Default
        } else {
            buildCustomUiFontFamilyOrNull(normalizedPath) ?: FontFamily.Default
        }
    }
}

@OptIn(ExperimentalTextApi::class)
internal fun buildCustomUiFontFamilyOrNull(path: String): FontFamily? {
    val target = File(path)
    if (!target.exists()) return null
    val cacheKey = if (target.isDirectory) {
        "${target.absolutePath}|dir|${target.lastModified()}|${target.list()?.size ?: 0}"
    } else {
        "${target.absolutePath}|file|${target.lastModified()}|${target.length()}"
    }
    customUiFontFamilyCache[cacheKey]?.let { return it }
    val built = buildCustomUiFontFamilyUncached(target) ?: return null
    customUiFontFamilyCache[cacheKey] = built
    return built
}

@OptIn(ExperimentalTextApi::class)
private fun buildCustomUiFontFamilyUncached(target: File): FontFamily? {
    if (target.isDirectory) {
        val candidates = target.listFiles()
            ?.filter { it.isFile && it.length() > 128L && hasValidOpenTypeMagic(it) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            .orEmpty()
        if (candidates.isEmpty()) return null
        val hasUltralightSibling = candidates.any { fileNameHasUltralightToken(it.name) }
        val filesByWeight = linkedMapOf<FontWeight, Pair<Int, File>>()
        candidates.forEach { file ->
            val validTypeface = runCatching { Typeface.createFromFile(file) }.getOrNull()
            if (validTypeface == null || validTypeface === Typeface.DEFAULT) return@forEach
            val weight = resolveFontWeightForFile(file, hasUltralightSibling = hasUltralightSibling)
            val priority = staticFileWeightPriority(file.name)
            val existing = filesByWeight[weight]
            if (existing == null || priority > existing.first) {
                filesByWeight[weight] = priority to file
            }
        }
        if (filesByWeight.isEmpty()) return null
        val fonts = filesByWeight.entries
            .sortedBy { it.key.weight }
            .map { (weight, pair) -> Font(file = pair.second, weight = weight) }
            .toMutableList()
        // Only synthesize a Bold(700) fallback when the heaviest static weight is <= Medium(500).
        // Families that already provide a native SemiBold(600) (e.g. 6-weight PingFang SC) stay
        // crisp & native instead of double-emboldening 600 into a bloated ~850-900 stroke.
        val heaviestEntry = filesByWeight.entries.maxByOrNull { it.key.weight }
        if (heaviestEntry != null && heaviestEntry.key.weight == FontWeight.Medium.weight) {
            fonts += SynthesizedBoldFileFont(
                file = heaviestEntry.value.second,
                weight = FontWeight.Bold,
            )
        }
        return runCatching { FontFamily(fonts) }.getOrNull()
    }
    if (!target.isFile || target.length() <= 128L) return null
    val validTypeface = runCatching { Typeface.createFromFile(target) }.getOrNull() ?: return null
    if (validTypeface === Typeface.DEFAULT) return null
    val meta = readOpenTypeFontMeta(target)
    return runCatching {
        if (meta.hasVariableWeightAxis) {
            val weightCoords = resolveVariableFontWeightCoords(meta)
            val slots = listOf(
                FontWeight.Thin,
                FontWeight.ExtraLight,
                FontWeight.Light,
                FontWeight.Normal,
                FontWeight.Medium,
                FontWeight.SemiBold,
                FontWeight.Bold,
                FontWeight.ExtraBold,
                FontWeight.Black,
            )
            FontFamily(
                slots.map { slot ->
                    val wghtCoord = (weightCoords[slot] ?: slot.weight.toFloat())
                        .coerceIn(1f, 1000f)
                    VariableAxisFileFont(
                        file = target,
                        weight = slot,
                        wghtCoord = wghtCoord,
                    )
                },
            )
        } else {
            val weight = resolveFontWeightForFile(target, metaOverride = meta)
            FontFamily(Font(file = target, weight = weight))
        }
    }.getOrNull()
}

/**
 * Resolves the best matching font file for a requested numeric weight (`100..900`) from either a
 * single font file or a managed multi-weight family directory (used by Reader native typography).
 */
internal fun resolveFontFileForWeight(path: String, targetWeight: Int): File? {
    val target = File(path)
    if (target.isFile && target.canRead() && target.length() > 0L) return target
    if (!target.isDirectory) return null
    val candidates = target.listFiles()
        ?.filter { it.isFile && it.canRead() && it.length() > 128L && hasValidOpenTypeMagic(it) }
        .orEmpty()
    if (candidates.isEmpty()) return null
    val hasUltralightSibling = candidates.any { fileNameHasUltralightToken(it.name) }
    val clamped = targetWeight.coerceIn(100, 900)
    return candidates.minByOrNull { file ->
        kotlin.math.abs(resolveFontWeightForFile(file, hasUltralightSibling = hasUltralightSibling).weight - clamped)
    }
}

@OptIn(ExperimentalTextApi::class)
private class VariableAxisFileFont(
    val file: File,
    override val weight: FontWeight,
    val wghtCoord: Float,
    override val style: FontStyle = FontStyle.Normal,
) : AndroidFont(
    loadingStrategy = FontLoadingStrategy.Blocking,
    typefaceLoader = VariableAxisFileFontLoader,
    variationSettings = FontVariation.Settings(
        FontVariation.weight(wghtCoord.roundToInt().coerceIn(1, 1000)),
    ),
) {
    override fun equals(other: Any?): Boolean =
        other is VariableAxisFileFont &&
            file == other.file &&
            weight == other.weight &&
            wghtCoord == other.wghtCoord &&
            style == other.style

    override fun hashCode(): Int {
        var h = file.hashCode()
        h = 31 * h + weight.hashCode()
        h = 31 * h + wghtCoord.toBits()
        h = 31 * h + style.hashCode()
        return h
    }
}

private object VariableAxisFileFontLoader : AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
        val target = font as? VariableAxisFileFont ?: return null
        return runCatching {
            Typeface.Builder(target.file)
                .setFontVariationSettings(arrayOf(FontVariationAxis("wght", target.wghtCoord)))
                .setWeight(target.weight.weight)
                .setItalic(target.style == FontStyle.Italic)
                .build()
        }.getOrNull() ?: runCatching { Typeface.createFromFile(target.file) }.getOrNull()
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? =
        loadBlocking(context, font)
}

private class SynthesizedBoldFileFont(
    val file: File,
    override val weight: FontWeight,
    override val style: FontStyle = FontStyle.Normal,
) : AndroidFont(
    loadingStrategy = FontLoadingStrategy.Blocking,
    typefaceLoader = SynthesizedBoldFileFontLoader,
    variationSettings = FontVariation.Settings(),
) {
    override fun equals(other: Any?): Boolean =
        other is SynthesizedBoldFileFont && file == other.file && weight == other.weight && style == other.style

    override fun hashCode(): Int = 31 * (31 * file.hashCode() + weight.hashCode()) + style.hashCode()
}

private object SynthesizedBoldFileFontLoader : AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
        val target = font as? SynthesizedBoldFileFont ?: return null
        val base = Typeface.Builder(target.file)
            .setWeight(400)
            .setItalic(false)
            .build()
            ?: Typeface.createFromFile(target.file)
        return Typeface.create(base, target.weight.weight.coerceIn(700, 900), false)
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? =
        loadBlocking(context, font)
}

val LocalSquartorUiFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

/**
 * Temporarily restores [FontFamily.Default] for WYSIWYG "默认 / 系统默认" font-picker preview chips
 * so users can visually compare the system default font against imported custom fonts.
 */
@Composable
fun WithSystemDefaultFont(content: @Composable () -> Unit) {
    val baseStyle = LocalTextStyle.current
    CompositionLocalProvider(
        LocalSquartorUiFontFamily provides FontFamily.Default,
        LocalTextStyle provides baseStyle.copy(fontFamily = FontFamily.Default),
        content = content,
    )
}

/**
 * Wires [SquartorTypography] and the active [uiFontFamily] into Compose `MaterialTheme.typography`
 * so every `Text(...)` across the app inherits the system default font (or user-imported UI font)
 * uniformly across Latin, digits, and CJK without affecting the isolated Reader book-body paint pipeline.
 */
fun buildSquartorMaterialTypography(uiFontFamily: FontFamily): Typography = Typography(
    displaySmall = SquartorTypography.BasePageHero.copy(fontFamily = uiFontFamily),
    headlineLarge = SquartorTypography.BasePageHero.copy(fontFamily = uiFontFamily),
    headlineMedium = SquartorTypography.BaseTopBarTitle.copy(fontFamily = uiFontFamily),
    headlineSmall = SquartorTypography.BaseSheetTitle.copy(fontFamily = uiFontFamily),
    titleLarge = SquartorTypography.BaseTopBarTitle.copy(fontFamily = uiFontFamily),
    titleMedium = SquartorTypography.BaseSheetTitle.copy(fontFamily = uiFontFamily),
    titleSmall = SquartorTypography.BaseCardTitle.copy(fontFamily = uiFontFamily),
    bodyLarge = SquartorTypography.BaseBody.copy(fontFamily = uiFontFamily),
    bodyMedium = SquartorTypography.BaseSubhead.copy(fontFamily = uiFontFamily),
    bodySmall = SquartorTypography.BaseCaption.copy(fontFamily = uiFontFamily),
    labelLarge = SquartorTypography.BaseSubhead.copy(fontFamily = uiFontFamily),
    labelMedium = SquartorTypography.BaseCaption.copy(fontFamily = uiFontFamily),
    labelSmall = SquartorTypography.BaseMicroBadge.copy(fontFamily = uiFontFamily),
)

internal data class ImportedUiFontResult(
    val displayName: String,
    val filePath: String,
)

/**
 * Validates and imports one or more user-selected local `.ttf` / `.otf` / `.ttc` UI font files
 * from SAF [uris] into private app storage (`filesDir/ui_fonts/`).
 * - Single file: stored directly as one managed font file (variable `fvar` or static single weight).
 * - Multiple files: grouped into a managed family directory with weight-prefixed filenames so
 *   Regular / Medium / Semibold / Bold / Light render with authentic per-weight glyphs.
 */
internal fun importCustomUiFontsFromUris(
    context: Context,
    uris: List<Uri>,
): ImportedUiFontResult? {
    val distinctUris = uris.distinct()
    if (distinctUris.isEmpty()) return null
    val resolver = context.contentResolver
    val uiFontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
    val stamp = System.currentTimeMillis()

    data class StagedFont(
        val sourceFileName: String,
        val cleanBaseName: String,
        val ext: String,
        val tempFile: File,
        val meta: OpenTypeFontMeta,
    )

    val staged = mutableListOf<StagedFont>()
    var idx = 0
    for (uri in distinctUris) {
        val rawName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.trim().orEmpty()
        val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
        val sourceFileName = rawName.ifBlank { fallbackName }.ifBlank { "custom_ui_font_$idx.ttf" }
        val lower = sourceFileName.lowercase(Locale.ROOT)
        val ext = when {
            lower.endsWith(".otf") -> "otf"
            lower.endsWith(".ttf") -> "ttf"
            lower.endsWith(".ttc") -> "ttc"
            else -> "ttf"
        }
        val cleanBaseName = sourceFileName
            .substringBeforeLast('.')
            .trim()
            .ifBlank { "自定义界面字体" }
        val tempFile = File(uiFontsDir, "import_${stamp}_${idx++}.$ext")
        val ok = try {
            val copiedBytes = resolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: 0L
            if (copiedBytes <= 128L || !hasValidOpenTypeMagic(tempFile)) {
                false
            } else {
                val parsed = runCatching { Typeface.createFromFile(tempFile) }.getOrNull()
                parsed != null && parsed !== Typeface.DEFAULT
            }
        } catch (_: Throwable) {
            false
        }
        if (ok) {
            staged += StagedFont(
                sourceFileName = sourceFileName,
                cleanBaseName = cleanBaseName,
                ext = ext,
                tempFile = tempFile,
                meta = readOpenTypeFontMeta(tempFile),
            )
        } else {
            runCatching { tempFile.delete() }
        }
    }

    if (staged.isEmpty()) return null

    if (staged.size == 1) {
        val only = staged.first()
        val safeBase = only.cleanBaseName
            .replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fff_-]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "ui_font" }
        val finalFile = File(uiFontsDir, "${safeBase}_$stamp.${only.ext}")
        if (!only.tempFile.renameTo(finalFile)) {
            only.tempFile.copyTo(finalFile, overwrite = true)
            runCatching { only.tempFile.delete() }
        }
        return ImportedUiFontResult(
            displayName = only.cleanBaseName,
            filePath = finalFile.absolutePath,
        )
    }

    val hasUltralightSibling = staged.any { fileNameHasUltralightToken(it.sourceFileName) }
    val hasDemiboldSibling = staged.any {
        val l = it.sourceFileName.lowercase(Locale.ROOT)
        l.contains("demibold") || l.contains("demi-bold") || l.contains("demi_bold")
    }
    val hasSemiboldSibling = staged.any {
        val l = it.sourceFileName.lowercase(Locale.ROOT)
        l.contains("semibold") || l.contains("semi-bold") || l.contains("semi_bold")
    }
    val hasExtraBoldSibling = staged.any {
        val l = it.sourceFileName.lowercase(Locale.ROOT)
        l.contains("extrabold") || l.contains("extra-bold") || l.contains("extra_bold") || l.contains("ultrabold")
    }
    val maxStaticOs2 = staged.mapNotNull { it.meta.os2WeightClass }.maxOrNull() ?: 900
    val compressedFiveHeavyStatic = hasDemiboldSibling && hasSemiboldSibling && !hasExtraBoldSibling && maxStaticOs2 <= 750
    val familyBase = resolveUiFontFamilyBaseName(staged.map { it.sourceFileName })
    val safeFamilyDirName = familyBase
        .replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fff_-]+"), "_")
        .trim('_')
        .take(36)
        .ifBlank { "ui_font_family" }
    val familyDir = File(uiFontsDir, "${safeFamilyDirName}_$stamp").apply { mkdirs() }
    val orderedStaged = staged.sortedByDescending { staticFileWeightPriority(it.sourceFileName) }
    val usedWeights = linkedSetOf<FontWeight>()
    var savedCount = 0
    try {
        orderedStaged.forEach { item ->
            val resolvedWeight = resolveFontWeightForFile(
                file = item.tempFile,
                fileNameOverride = item.sourceFileName,
                hasUltralightSibling = hasUltralightSibling,
                compressedFiveHeavyScale = compressedFiveHeavyStatic,
                metaOverride = item.meta,
            )
            if (!usedWeights.add(resolvedWeight)) {
                runCatching { item.tempFile.delete() }
                return@forEach
            }
            val safeLeaf = item.cleanBaseName
                .replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fff_-]+"), "_")
                .trim('_')
                .take(32)
                .ifBlank { "weight" }
            val dest = File(familyDir, "w${resolvedWeight.weight}_${safeLeaf}.${item.ext}")
            if (!item.tempFile.renameTo(dest)) {
                item.tempFile.copyTo(dest, overwrite = true)
                runCatching { item.tempFile.delete() }
            }
            savedCount += 1
        }
        if (savedCount == 0) {
            runCatching { familyDir.deleteRecursively() }
            return null
        }
        val displayLabel = if (savedCount > 1) {
            "$familyBase · $savedCount 字重"
        } else {
            staged.first().cleanBaseName
        }
        return ImportedUiFontResult(
            displayName = displayLabel,
            filePath = familyDir.absolutePath,
        )
    } catch (_: Throwable) {
        staged.forEach { runCatching { it.tempFile.delete() } }
        runCatching { familyDir.deleteRecursively() }
        return null
    }
}

internal fun importCustomUiFontFromUri(
    context: Context,
    uri: Uri,
): ImportedUiFontResult? = importCustomUiFontsFromUris(context, listOf(uri))

internal fun deleteManagedUiFontFileIfOwned(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    evictCachedUiFontFamily(path)
    runCatching {
        val managedDirs = listOf(
            File(context.filesDir, "ui_fonts").canonicalFile,
            File(context.filesDir, "fonts").canonicalFile,
        )
        val target = File(path).canonicalFile
        val parent = target.parentFile
        if (parent != null && parent in managedDirs) {
            if (target.isDirectory) {
                target.deleteRecursively()
            } else if (target.isFile) {
                target.delete()
            }
        }
    }
}

internal data class OpenTypeFontMeta(
    val hasVariableWeightAxis: Boolean = false,
    val os2WeightClass: Int? = null,
    val wghtMin: Float? = null,
    val wghtDefault: Float? = null,
    val wghtMax: Float? = null,
    val namedWeightInstances: Map<FontWeight, Float> = emptyMap(),
)

/**
 * Maps standard Compose [FontWeight] slots (`100..900`) onto the variable font's actual OpenType
 * `wght` axis coordinate range (`wghtMin..wghtMax`) and designer-authored named instances.
 *
 * Fonts with compressed optical scales (e.g. `wght 150..700` with `Regular = 330, Medium = 380,
 * Semibold = 520, Bold = 630, Heavy = 700`) would otherwise render every text 1~2 grades too thick
 * if raw `400..700` values were passed directly into `FontVariation.weight(...)`.
 */
internal fun resolveVariableFontWeightCoords(meta: OpenTypeFontMeta): Map<FontWeight, Float> {
    val slots = listOf(
        FontWeight.Thin,
        FontWeight.ExtraLight,
        FontWeight.Light,
        FontWeight.Normal,
        FontWeight.Medium,
        FontWeight.SemiBold,
        FontWeight.Bold,
        FontWeight.ExtraBold,
        FontWeight.Black,
    )
    val minW = (meta.wghtMin ?: 100f).coerceIn(1f, 1000f)
    val maxW = (meta.wghtMax ?: 900f).coerceIn(minW, 1000f)
    val defW = (meta.wghtDefault ?: 400f).coerceIn(minW, maxW)

    val anchors = sortedMapOf<Int, Float>()
    meta.namedWeightInstances.forEach { (fw, coord) ->
        anchors[fw.weight] = coord.coerceIn(minW, maxW)
    }
    anchors.putIfAbsent(FontWeight.Normal.weight, defW)
    anchors.putIfAbsent(FontWeight.Thin.weight, minW)
    anchors.putIfAbsent(FontWeight.Black.weight, maxW)

    val out = LinkedHashMap<FontWeight, Float>(slots.size)
    var prevCoord = minW
    for (slot in slots) {
        val w = slot.weight
        val raw = anchors[w] ?: run {
            val lowerEntry = anchors.entries.lastOrNull { it.key < w }
            val upperEntry = anchors.entries.firstOrNull { it.key > w }
            when {
                lowerEntry != null && upperEntry != null && upperEntry.key > lowerEntry.key -> {
                    val t = (w - lowerEntry.key).toFloat() / (upperEntry.key - lowerEntry.key).toFloat()
                    lowerEntry.value + (upperEntry.value - lowerEntry.value) * t
                }
                lowerEntry != null -> lowerEntry.value
                upperEntry != null -> upperEntry.value
                else -> w.toFloat().coerceIn(minW, maxW)
            }
        }
        val clamped = raw.coerceIn(prevCoord, maxW)
        out[slot] = clamped
        prevCoord = clamped
    }
    return out
}

internal fun staticFileWeightPriority(fileName: String): Int {
    val normalized = fileName.substringBeforeLast('.')
        .replace(Regex("([a-z])([A-Z])"), "$1 $2")
        .lowercase(Locale.ROOT)
    val tokens = normalized.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    val joined = tokens.joinToString("")
    return when {
        "regular" in tokens -> 2
        "semibold" in joined -> 2
        "black" in tokens -> 2
        "normal" in tokens || "demibold" in joined || "demi" in tokens -> 1
        else -> 1
    }
}

private fun matchNamedInstanceWeight(
    subfamilyName: String,
    hasUltralightSibling: Boolean,
): Pair<FontWeight, Int>? {
    val lower = subfamilyName.trim().lowercase(Locale.ROOT)
    if (lower.isEmpty()) return null
    if (lower.contains("italic") || lower.contains("oblique")) return null
    val normalized = subfamilyName
        .replace(Regex("([a-z])([A-Z])"), "$1 $2")
        .lowercase(Locale.ROOT)
    val tokens = normalized.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    val joined = tokens.joinToString("")
    return when {
        "ultralight" in joined || "hairline" in tokens -> FontWeight.Thin to 2
        "extralight" in joined -> FontWeight.ExtraLight to 2
        "extrabold" in joined || "ultrabold" in joined -> FontWeight.ExtraBold to 2
        "semibold" in joined -> FontWeight.SemiBold to 2
        "demibold" in joined || "demi" in tokens -> FontWeight.SemiBold to 1
        "thin" in tokens -> (if (hasUltralightSibling) FontWeight.ExtraLight else FontWeight.Thin) to 2
        "light" in tokens -> FontWeight.Light to 2
        "regular" in tokens -> FontWeight.Normal to 2
        "normal" in tokens || "book" in tokens || "roman" in tokens -> FontWeight.Normal to 1
        "medium" in tokens -> FontWeight.Medium to 2
        "bold" in tokens -> FontWeight.Bold to 2
        "black" in tokens -> FontWeight.Black to 2
        "heavy" in tokens -> FontWeight.Black to 1
        else -> null
    }
}

/**
 * Lightweight SFNT/TTC binary header parser extracting:
 * - whether the font defines a true OpenType variable weight axis (`fvar` containing `wght`),
 *   its exact `(min, default, max)` coordinate bounds, and its designer-authored named instances;
 * - the `OS/2` table's `usWeightClass` (100..900) for static weight identification.
 */
internal fun readOpenTypeFontMeta(file: File): OpenTypeFontMeta {
    if (!file.isFile || file.length() < 12L) return OpenTypeFontMeta()
    return runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val fileLen = raf.length()
            val header = ByteArray(4)
            raf.readFully(header)
            val magicTag = String(header, Charsets.US_ASCII)
            val sfntOffset = if (magicTag == "ttcf") {
                if (fileLen < 16L) return@use OpenTypeFontMeta()
                raf.seek(8L)
                val numFonts = raf.readInt()
                if (numFonts <= 0) return@use OpenTypeFontMeta()
                raf.readInt().toLong() and 0xFFFFFFFFL
            } else {
                0L
            }
            if (sfntOffset + 12L > fileLen) return@use OpenTypeFontMeta()
            raf.seek(sfntOffset)
            val sfntTag = ByteArray(4)
            raf.readFully(sfntTag)
            val isTtf = sfntTag[0] == 0x00.toByte() && sfntTag[1] == 0x01.toByte() &&
                sfntTag[2] == 0x00.toByte() && sfntTag[3] == 0x00.toByte()
            val sfntAscii = String(sfntTag, Charsets.US_ASCII)
            if (!isTtf && sfntAscii != "OTTO" && sfntAscii != "true") {
                return@use OpenTypeFontMeta()
            }
            val numTables = raf.readUnsignedShort().coerceAtMost(128)
            raf.seek(sfntOffset + 12L)
            var fvarOffset = -1L
            var fvarLength = 0L
            var os2Offset = -1L
            var os2Length = 0L
            var nameOffset = -1L
            var nameLength = 0L
            val recBuf = ByteArray(16)
            for (i in 0 until numTables) {
                if (raf.filePointer + 16L > fileLen) break
                raf.readFully(recBuf)
                val recTag = String(recBuf, 0, 4, Charsets.US_ASCII)
                val recOffset = ((recBuf[8].toLong() and 0xFFL) shl 24) or
                    ((recBuf[9].toLong() and 0xFFL) shl 16) or
                    ((recBuf[10].toLong() and 0xFFL) shl 8) or
                    (recBuf[11].toLong() and 0xFFL)
                val recLength = ((recBuf[12].toLong() and 0xFFL) shl 24) or
                    ((recBuf[13].toLong() and 0xFFL) shl 16) or
                    ((recBuf[14].toLong() and 0xFFL) shl 8) or
                    (recBuf[15].toLong() and 0xFFL)
                when (recTag) {
                    "fvar" -> if (recLength >= 16L) {
                        fvarOffset = recOffset
                        fvarLength = recLength
                    }
                    "OS/2" -> if (recLength >= 6L) {
                        os2Offset = recOffset
                        os2Length = recLength
                    }
                    "name" -> if (recLength >= 6L) {
                        nameOffset = recOffset
                        nameLength = recLength
                    }
                }
            }
            var hasWghtAxis = false
            var wghtMin: Float? = null
            var wghtDefault: Float? = null
            var wghtMax: Float? = null
            val namedWeightInstances = LinkedHashMap<FontWeight, Float>()
            if (fvarOffset >= 0L && fvarOffset + 16L <= fileLen && fvarLength >= 16L) {
                raf.seek(fvarOffset + 4L)
                val axesArrayOffset = raf.readUnsignedShort()
                raf.skipBytes(2) // reserved
                val axisCount = raf.readUnsignedShort().coerceAtMost(16)
                val axisSize = raf.readUnsignedShort().coerceAtLeast(20)
                val instanceCount = raf.readUnsignedShort().coerceAtMost(64)
                val instanceSize = raf.readUnsignedShort()
                val axisTagBuf = ByteArray(4)
                val axisDefaults = FloatArray(axisCount)
                var wghtAxisIndex = -1
                for (a in 0 until axisCount) {
                    val pos = fvarOffset + axesArrayOffset.toLong() + a.toLong() * axisSize.toLong()
                    if (pos + 16L > fileLen) break
                    raf.seek(pos)
                    raf.readFully(axisTagBuf)
                    val mn = raf.readInt() / 65536f
                    val df = raf.readInt() / 65536f
                    val mx = raf.readInt() / 65536f
                    axisDefaults[a] = df
                    if (String(axisTagBuf, Charsets.US_ASCII) == "wght") {
                        hasWghtAxis = true
                        wghtAxisIndex = a
                        wghtMin = mn
                        wghtDefault = df
                        wghtMax = mx
                    }
                }
                if (wghtAxisIndex >= 0 && instanceCount > 0 && instanceSize >= 4 + axisCount * 4 && nameOffset >= 0L && nameOffset + 6L <= fileLen) {
                    val rawInstances = ArrayList<Pair<Int, Float>>(instanceCount)
                    val neededNameIds = HashSet<Int>()
                    val instBase = fvarOffset + axesArrayOffset.toLong() + axisCount.toLong() * axisSize.toLong()
                    for (inst in 0 until instanceCount) {
                        val ipos = instBase + inst.toLong() * instanceSize.toLong()
                        if (ipos + 4L + axisCount.toLong() * 4L > fileLen) break
                        raf.seek(ipos)
                        val subfamilyNameId = raf.readUnsignedShort()
                        raf.skipBytes(2) // flags
                        var otherAxesDefault = true
                        var wghtCoord = wghtDefault ?: 400f
                        for (a in 0 until axisCount) {
                            val coord = raf.readInt() / 65536f
                            if (a == wghtAxisIndex) {
                                wghtCoord = coord
                            } else if (abs(coord - axisDefaults[a]) > 0.5f) {
                                otherAxesDefault = false
                            }
                        }
                        if (otherAxesDefault) {
                            rawInstances += subfamilyNameId to wghtCoord
                            neededNameIds += subfamilyNameId
                        }
                    }
                    if (neededNameIds.isNotEmpty()) {
                        val decodedNames = readSelectedOpenTypeNames(
                            raf = raf,
                            fileLen = fileLen,
                            nameOffset = nameOffset,
                            nameLength = nameLength,
                            neededIds = neededNameIds,
                        )
                        val hasUltralightInst = rawInstances.any { (nid, _) ->
                            val n = decodedNames[nid].orEmpty().lowercase(Locale.ROOT)
                            n.contains("ultralight") || n.contains("ultra-light") || n.contains("hairline")
                        }
                        val instanceLabelsLower = rawInstances.mapNotNull { (nid, _) ->
                            decodedNames[nid]?.trim()?.lowercase(Locale.ROOT)
                        }
                        val hasDemiboldInst = instanceLabelsLower.any {
                            it.contains("demibold") || it.contains("demi-bold") || it == "demi"
                        }
                        val hasSemiboldInst = instanceLabelsLower.any {
                            it.contains("semibold") || it.contains("semi-bold")
                        }
                        val hasExtraBoldInst = instanceLabelsLower.any {
                            it.contains("extrabold") || it.contains("extra-bold") || it.contains("ultrabold")
                        }
                        // Compressed 10-weight CJK variable fonts (e.g. wght 150..700 with default
                        // Regular < 380 and both Demibold + Semibold + Bold + Heavy without ExtraBold)
                        // have a sub-400 optical floor (`Regular ~ 330, Medium ~ 380, Demibold ~ 450`)
                        // and a steep `+110` jump between Semibold (`520`) and Bold (`630`).
                        // Calibrate smoothly onto Compose's 100..900 ladder via continuous axis
                        // interpolation so Normal/Medium/SemiBold match standard UI presence while
                        // Bold stays crisp between Semibold and Bold without heavy stroke bloat.
                        val compressedTenWeightOptical = hasDemiboldInst &&
                            hasSemiboldInst &&
                            !hasExtraBoldInst &&
                            (wghtMax ?: 900f) <= 750f &&
                            (wghtDefault ?: 400f) < 380f
                        if (compressedTenWeightOptical) {
                            val rawByKey = HashMap<String, Float>()
                            for ((nid, coord) in rawInstances) {
                                val label = decodedNames[nid] ?: continue
                                val lower = label.trim().lowercase(Locale.ROOT)
                                if (lower.isEmpty() || lower.contains("italic") || lower.contains("oblique")) continue
                                val normalized = label.replace(Regex("([a-z])([A-Z])"), "$1 $2").lowercase(Locale.ROOT)
                                val tokens = normalized.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
                                val joined = tokens.joinToString("")
                                val key = when {
                                    "ultralight" in joined || "hairline" in tokens -> "thin"
                                    "extralight" in joined -> "extralight"
                                    "semibold" in joined -> "semibold"
                                    "demibold" in joined || "demi" in tokens -> "demibold"
                                    "thin" in tokens -> "thin"
                                    "light" in tokens -> "light"
                                    "regular" in tokens -> "regular"
                                    "normal" in tokens -> "normal"
                                    "medium" in tokens -> "medium"
                                    "bold" in tokens -> "bold"
                                    "heavy" in tokens || "black" in tokens -> "heavy"
                                    else -> null
                                }
                                if (key != null) rawByKey.putIfAbsent(key, coord)
                            }
                            val thinC = rawByKey["thin"] ?: (wghtMin ?: 150f)
                            val extraLightC = rawByKey["extralight"]
                                ?: ((thinC + (rawByKey["light"] ?: 250f)) * 0.5f).roundToInt().toFloat()
                            val lightC = rawByKey["normal"]
                                ?: run {
                                    val l = rawByKey["light"] ?: extraLightC
                                    val r = rawByKey["regular"] ?: (wghtDefault ?: 330f)
                                    ((l + r) * 0.5f).roundToInt().toFloat()
                                }
                            val mediumC = rawByKey["medium"] ?: (wghtDefault ?: 380f)
                            val demiboldC = rawByKey["demibold"] ?: mediumC
                            val semiboldC = rawByKey["semibold"] ?: demiboldC
                            val boldC = rawByKey["bold"] ?: semiboldC
                            val heavyC = rawByKey["heavy"] ?: (wghtMax ?: 700f)

                            namedWeightInstances[FontWeight.Thin] = thinC
                            namedWeightInstances[FontWeight.ExtraLight] = extraLightC
                            namedWeightInstances[FontWeight.Light] = lightC
                            namedWeightInstances[FontWeight.Normal] = mediumC
                            namedWeightInstances[FontWeight.Medium] = demiboldC
                            namedWeightInstances[FontWeight.SemiBold] =
                                (demiboldC + (semiboldC - demiboldC) * 0.80f).roundToInt().toFloat()
                            namedWeightInstances[FontWeight.Bold] =
                                (semiboldC + (boldC - semiboldC) * 0.36f).roundToInt().toFloat()
                            namedWeightInstances[FontWeight.ExtraBold] = boldC
                            namedWeightInstances[FontWeight.Black] = heavyC
                        } else {
                            val bestPriorities = HashMap<FontWeight, Int>()
                            for ((nid, coord) in rawInstances) {
                                val label = decodedNames[nid] ?: continue
                                val matched = matchNamedInstanceWeight(
                                    subfamilyName = label,
                                    hasUltralightSibling = hasUltralightInst,
                                ) ?: continue
                                val (fw, prio) = matched
                                val prevPrio = bestPriorities[fw] ?: -1
                                if (prio > prevPrio) {
                                    bestPriorities[fw] = prio
                                    namedWeightInstances[fw] = coord
                                }
                            }
                        }
                    }
                }
            }
            var os2Weight: Int? = null
            if (os2Offset >= 0L && os2Offset + 6L <= fileLen && os2Length >= 6L) {
                raf.seek(os2Offset + 4L)
                val rawWeight = raf.readUnsignedShort()
                os2Weight = when {
                    rawWeight in 1..9 -> rawWeight * 100
                    rawWeight in 100..999 -> rawWeight
                    else -> null
                }
            }
            OpenTypeFontMeta(
                hasVariableWeightAxis = hasWghtAxis,
                os2WeightClass = os2Weight,
                wghtMin = wghtMin,
                wghtDefault = wghtDefault,
                wghtMax = wghtMax,
                namedWeightInstances = namedWeightInstances,
            )
        }
    }.getOrElse { OpenTypeFontMeta() }
}

private fun readSelectedOpenTypeNames(
    raf: RandomAccessFile,
    fileLen: Long,
    nameOffset: Long,
    nameLength: Long,
    neededIds: Set<Int>,
): Map<Int, String> {
    if (nameOffset + 6L > fileLen || nameLength < 6L) return emptyMap()
    raf.seek(nameOffset)
    raf.skipBytes(2) // format
    val count = raf.readUnsignedShort().coerceAtMost(2048)
    val stringStorageOffset = raf.readUnsignedShort().toLong()
    val result = HashMap<Int, String>(neededIds.size)
    val resultRank = HashMap<Int, Int>(neededIds.size)
    val recBuf = ByteArray(12)
    for (i in 0 until count) {
        val recPos = nameOffset + 6L + i.toLong() * 12L
        if (recPos + 12L > fileLen) break
        raf.seek(recPos)
        raf.readFully(recBuf)
        val platformId = ((recBuf[0].toInt() and 0xFF) shl 8) or (recBuf[1].toInt() and 0xFF)
        val encodingId = ((recBuf[2].toInt() and 0xFF) shl 8) or (recBuf[3].toInt() and 0xFF)
        val languageId = ((recBuf[4].toInt() and 0xFF) shl 8) or (recBuf[5].toInt() and 0xFF)
        val nameId = ((recBuf[6].toInt() and 0xFF) shl 8) or (recBuf[7].toInt() and 0xFF)
        if (nameId !in neededIds) continue
        val rank = when {
            platformId == 3 && encodingId == 1 && languageId == 0x0409 -> 4
            platformId == 3 && encodingId == 1 -> 3
            platformId == 0 -> 2
            platformId == 1 && encodingId == 0 -> 1
            else -> 0
        }
        if (rank <= (resultRank[nameId] ?: 0)) continue
        val strLen = (((recBuf[8].toInt() and 0xFF) shl 8) or (recBuf[9].toInt() and 0xFF)).coerceAtMost(256)
        val strOff = ((recBuf[10].toInt() and 0xFF) shl 8) or (recBuf[11].toInt() and 0xFF)
        val absPos = nameOffset + stringStorageOffset + strOff.toLong()
        if (strLen <= 0 || absPos + strLen.toLong() > fileLen) continue
        val bytes = ByteArray(strLen)
        raf.seek(absPos)
        raf.readFully(bytes)
        val charset = if (platformId == 3 || platformId == 0) Charsets.UTF_16BE else Charsets.ISO_8859_1
        val decoded = String(bytes, charset).trim()
        if (decoded.isNotEmpty()) {
            result[nameId] = decoded
            resultRank[nameId] = rank
        }
    }
    return result
}

private val MANAGED_WEIGHT_PREFIX_REGEX = Regex("^w([1-9]00)_", RegexOption.IGNORE_CASE)
private val UI_FONT_WEIGHT_SUFFIX_REGEX = Regex(
    "(?:[-_\\s.]?(?:ultralight|ultra-light|ultra_light|hairline|extralight|extra-light|extra_light|extrabold|extra-bold|extra_bold|ultrabold|ultra-bold|ultra_bold|semibold|semi-bold|semi_bold|demibold|demi-bold|demi_bold|demi|regular|normal|medium|light|thin|bold|heavy|black|book|roman|vf|variable))+$",
    RegexOption.IGNORE_CASE,
)

internal fun fileNameHasUltralightToken(fileName: String): Boolean {
    val stem = fileName.substringBeforeLast('.').lowercase(Locale.ROOT)
    return stem.contains("ultralight") || stem.contains("ultra-light") ||
        stem.contains("ultra_light") || stem.contains("hairline")
}

internal fun inferUiFontWeightFromName(
    fileName: String,
    hasUltralightSibling: Boolean = false,
    compressedFiveHeavyScale: Boolean = false,
): FontWeight? {
    val stem = fileName.substringBeforeLast('.')
    MANAGED_WEIGHT_PREFIX_REGEX.find(stem)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { w ->
        return snapIntWeightToFontWeight(w)
    }
    val normalized = stem
        .replace(Regex("([a-z])([A-Z])"), "$1 $2")
        .lowercase(Locale.ROOT)
    val tokens = normalized.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    val joined = tokens.joinToString("")
    return when {
        "ultralight" in joined || "hairline" in tokens -> FontWeight.Thin
        "extralight" in joined -> FontWeight.ExtraLight
        "extrabold" in joined || "ultrabold" in joined -> FontWeight.ExtraBold
        "semibold" in joined -> if (compressedFiveHeavyScale) FontWeight.Bold else FontWeight.SemiBold
        "demibold" in joined || "demi" in tokens -> FontWeight.SemiBold
        "thin" in tokens -> if (hasUltralightSibling) FontWeight.ExtraLight else FontWeight.Thin
        "light" in tokens -> FontWeight.Light
        "regular" in tokens || "normal" in tokens || "book" in tokens || "roman" in tokens -> FontWeight.Normal
        "medium" in tokens -> FontWeight.Medium
        "bold" in tokens -> if (compressedFiveHeavyScale) FontWeight.ExtraBold else FontWeight.Bold
        "heavy" in tokens || "black" in tokens -> FontWeight.Black
        else -> null
    }
}

internal fun snapIntWeightToFontWeight(weightClass: Int): FontWeight = when {
    weightClass < 150 -> FontWeight.Thin
    weightClass < 250 -> FontWeight.ExtraLight
    weightClass < 350 -> FontWeight.Light
    weightClass < 450 -> FontWeight.Normal
    weightClass < 550 -> FontWeight.Medium
    weightClass < 650 -> FontWeight.SemiBold
    weightClass < 750 -> FontWeight.Bold
    weightClass < 850 -> FontWeight.ExtraBold
    else -> FontWeight.Black
}

internal fun resolveFontWeightForFile(
    file: File,
    fileNameOverride: String? = null,
    hasUltralightSibling: Boolean = false,
    compressedFiveHeavyScale: Boolean = false,
    metaOverride: OpenTypeFontMeta? = null,
): FontWeight {
    val effectiveName = fileNameOverride ?: file.name
    inferUiFontWeightFromName(
        fileName = effectiveName,
        hasUltralightSibling = hasUltralightSibling,
        compressedFiveHeavyScale = compressedFiveHeavyScale,
    )?.let { return it }
    val meta = metaOverride ?: readOpenTypeFontMeta(file)
    meta.os2WeightClass?.let { return snapIntWeightToFontWeight(it) }
    return FontWeight.Normal
}

internal fun resolveUiFontFamilyBaseName(sourceFileNames: List<String>): String {
    val stripped = sourceFileNames.map { raw ->
        val stem = raw.substringBeforeLast('.').trim()
        UI_FONT_WEIGHT_SUFFIX_REGEX.replace(stem, "").trim('-', '_', ' ', '.')
            .ifBlank { stem }
    }
    return stripped.firstOrNull { it.isNotBlank() } ?: "自定义界面字体"
}

internal fun hasValidOpenTypeMagic(file: File): Boolean {
    if (!file.isFile || file.length() < 4L) return false
    val header = ByteArray(4)
    val read = runCatching {
        file.inputStream().use { it.read(header) }
    }.getOrDefault(0)
    if (read < 4) return false
    val isTtf = header[0] == 0x00.toByte() && header[1] == 0x01.toByte() &&
        header[2] == 0x00.toByte() && header[3] == 0x00.toByte()
    val tag = String(header, Charsets.US_ASCII)
    return isTtf || tag == "OTTO" || tag == "true" || tag == "ttcf"
}
