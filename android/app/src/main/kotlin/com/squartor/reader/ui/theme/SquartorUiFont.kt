package com.squartor.reader.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.squartor.reader.R
import java.io.File
import java.util.Locale

/**
 * Default embedded UI font family powered by Inter Variable v4.1 (SIL OFL) for Latin letters,
 * tabular digits (`tnum`), and punctuation; uncovered CJK ideographs fall back seamlessly via
 * Android Minikin to the device system Chinese font at the matching weight.
 */
@OptIn(ExperimentalTextApi::class)
val InterVariableUiFontFamily: FontFamily by lazy {
    runCatching {
        FontFamily(
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400)),
            ),
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(500)),
            ),
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(600)),
            ),
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.Bold,
                variationSettings = FontVariation.Settings(FontVariation.weight(700)),
            ),
            Font(
                resId = R.font.inter_variable,
                weight = FontWeight.ExtraBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(800)),
            ),
        )
    }.getOrElse { FontFamily.Default }
}

/**
 * Resolves the active App UI [FontFamily]:
 * - If [appFontPath] points to a validated local `.ttf`/`.otf` file, loads it with optical
 *   variable-weight hints (harmlessly ignored by static fonts, honored by variable fonts).
 * - Otherwise falls back to [InterVariableUiFontFamily] (or [FontFamily.Default] under Robolectric).
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun rememberSquartorUiFontFamily(appFontPath: String?): FontFamily {
    val isRobolectric = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    val normalizedPath = appFontPath?.trim()?.takeIf { it.isNotEmpty() }
    return remember(normalizedPath, isRobolectric) {
        if (isRobolectric) {
            FontFamily.Default
        } else if (normalizedPath != null) {
            buildCustomUiFontFamilyOrNull(normalizedPath) ?: InterVariableUiFontFamily
        } else {
            InterVariableUiFontFamily
        }
    }
}

@OptIn(ExperimentalTextApi::class)
internal fun buildCustomUiFontFamilyOrNull(path: String): FontFamily? {
    val file = File(path)
    if (!file.isFile || file.length() <= 128L) return null
    val validTypeface = runCatching { Typeface.createFromFile(file) }.getOrNull() ?: return null
    if (validTypeface === Typeface.DEFAULT) return null
    return runCatching {
        FontFamily(
            Font(
                file = file,
                weight = FontWeight.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400)),
            ),
            Font(
                file = file,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(500)),
            ),
            Font(
                file = file,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(600)),
            ),
            Font(
                file = file,
                weight = FontWeight.Bold,
                variationSettings = FontVariation.Settings(FontVariation.weight(700)),
            ),
            Font(
                file = file,
                weight = FontWeight.ExtraBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(800)),
            ),
        )
    }.getOrNull()
}

/**
 * Wires [SquartorTypography] and the active [uiFontFamily] into Compose `MaterialTheme.typography`
 * so every `Text(...)` across the app inherits Inter Variable (or user-imported UI font) cleanly
 * without affecting the isolated Reader book-body native paint pipeline.
 */
fun buildSquartorMaterialTypography(uiFontFamily: FontFamily): Typography = Typography(
    displaySmall = SquartorTypography.PageHero.copy(fontFamily = uiFontFamily),
    headlineLarge = SquartorTypography.PageHero.copy(fontFamily = uiFontFamily),
    headlineMedium = SquartorTypography.TopBarTitle.copy(fontFamily = uiFontFamily),
    headlineSmall = SquartorTypography.SheetTitle.copy(fontFamily = uiFontFamily),
    titleLarge = SquartorTypography.TopBarTitle.copy(fontFamily = uiFontFamily),
    titleMedium = SquartorTypography.SheetTitle.copy(fontFamily = uiFontFamily),
    titleSmall = SquartorTypography.CardTitle.copy(fontFamily = uiFontFamily),
    bodyLarge = SquartorTypography.Body.copy(fontFamily = uiFontFamily),
    bodyMedium = SquartorTypography.Subhead.copy(fontFamily = uiFontFamily),
    bodySmall = SquartorTypography.Caption.copy(fontFamily = uiFontFamily),
    labelLarge = SquartorTypography.Subhead.copy(fontFamily = uiFontFamily),
    labelMedium = SquartorTypography.Caption.copy(fontFamily = uiFontFamily),
    labelSmall = TextStyle(
        fontFamily = uiFontFamily,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
)

internal data class ImportedUiFontResult(
    val displayName: String,
    val filePath: String,
)

/**
 * Validates and imports a user-selected local `.ttf` / `.otf` UI font from a SAF [uri] into
 * private app storage (`filesDir/ui_fonts/`), verifying TrueType/OpenType header magic bytes and
 * Android [Typeface.createFromFile] before committing.
 */
internal fun importCustomUiFontFromUri(
    context: Context,
    uri: Uri,
): ImportedUiFontResult? {
    val resolver = context.contentResolver
    val rawName = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()?.trim().orEmpty()
    val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
    val sourceFileName = rawName.ifBlank { fallbackName }.ifBlank { "custom_ui_font.ttf" }
    val lower = sourceFileName.lowercase(Locale.ROOT)
    val ext = when {
        lower.endsWith(".otf") -> "otf"
        lower.endsWith(".ttf") -> "ttf"
        lower.endsWith(".ttc") -> "ttc"
        else -> "ttf"
    }
    val cleanDisplayName = sourceFileName
        .substringBeforeLast('.')
        .trim()
        .ifBlank { "自定义界面字体" }

    val uiFontsDir = File(context.filesDir, "ui_fonts").apply { mkdirs() }
    val tempFile = File(uiFontsDir, "import_${System.currentTimeMillis()}.$ext")
    try {
        val copiedBytes = resolver.openInputStream(uri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null
        if (copiedBytes <= 128L || !hasValidOpenTypeMagic(tempFile)) {
            tempFile.delete()
            return null
        }
        val parsed = runCatching { Typeface.createFromFile(tempFile) }.getOrNull()
        if (parsed == null || parsed === Typeface.DEFAULT) {
            tempFile.delete()
            return null
        }
        val safeBase = cleanDisplayName
            .replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fff_-]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "ui_font" }
        val finalFile = File(uiFontsDir, "${safeBase}_${System.currentTimeMillis()}.$ext")
        if (!tempFile.renameTo(finalFile)) {
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
        }
        return ImportedUiFontResult(
            displayName = cleanDisplayName,
            filePath = finalFile.absolutePath,
        )
    } catch (_: Throwable) {
        runCatching { tempFile.delete() }
        return null
    }
}

internal fun deleteManagedUiFontFileIfOwned(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    runCatching {
        val uiFontsDir = File(context.filesDir, "ui_fonts").canonicalFile
        val target = File(path).canonicalFile
        if (target.parentFile == uiFontsDir && target.isFile) {
            target.delete()
        }
    }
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
