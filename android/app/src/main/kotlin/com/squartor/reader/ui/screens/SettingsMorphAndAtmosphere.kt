package com.squartor.reader.ui.screens

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.squartor.reader.R
import com.squartor.reader.comic.VeneraComicDetails
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.data.TtsVoiceOption
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ThemeColorSource
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
internal data class SettingsHostBridge(
    val books: List<BookEntry> = emptyList(),
    val temporaryAppearanceOverride: AppearanceOverride = AppearanceOverride.none,
    val wallpaperSeedColor: Color? = null,
    val storageFeedbackMessage: String? = null,
    val isSystemDark: Boolean = false,
    val ttsSettings: TtsSettings = TtsSettings(),
    val availableTtsVoices: List<TtsVoiceOption> = emptyList(),
    val onUpdateTtsSettings: (TtsSettings) -> Unit = {},
    val onEnsureTtsVoicesLoaded: () -> Unit = {},
    val onClearStorageFeedback: () -> Unit = {},
    val onClearTemporaryOverride: () -> Unit = {},
    val onSetBrightnessPolicy: (AppBrightnessMode) -> Unit = {},
    val onSetThemeColorSource: (ThemeColorSource) -> Unit = {},
    val onSetCustomThemeColor: (Int) -> Unit = {},
    val onSetKeepScreenOn: (Boolean) -> Unit = {},
    val onSetTrackReadingStats: (Boolean) -> Unit = {},
    val onSetDefaultBookStorageMode: (BookStorageMode) -> Unit = {},
    val onReclaimRedundantCopies: () -> Unit = {},
    val onPickBookFiles: () -> Unit = {},
    val onPickBookFolder: () -> Unit = {},
    val onRegisterImportedFont: (ImportedFont, Boolean, Boolean) -> Unit = { _, _, _ -> },
    val onEnsureCustomShelves: (List<String>) -> Unit = {},
    val onUpdateBookCustomShelves: (String, Set<String>) -> Unit = { _, _ -> },
    val onUpsertWebComicBook: suspend (VeneraComicDetails, Set<String>) -> BookEntry = { _, _ ->
        error("onUpsertWebComicBook is not configured")
    },
    val onApplyImportedComicProgress: suspend (String, Int, Int, Int, Long) -> Unit = { _, _, _, _, _ -> },
    val onRecordImportedTransientComicHistory: suspend (String, String, String, String, String, String, Int, Int, Int, Long) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
)

// Use compositionLocalOf (NOT staticCompositionLocalOf!) because SettingsHostBridge holds `books`
// and updates on every book promotion/reorder — staticCompositionLocalOf at root forces a nuclear
// full-subtree recomposition of all 4 tabs (bypassing tab freezes) on every book exit!
internal val LocalSettingsHostBridge = compositionLocalOf<SettingsHostBridge?> { null }

internal enum class SettingsSubPage(val title: String) {
    Appearance("外观与材质"),
    Reading("阅读与排版"),
    RenderPerfLab("渲染与性能实验室"),
    Audiobook("听书与语音"),
    ComicSources("扩展与书源"),
    ContentBlocking("内容屏蔽"),
    Storage("存储空间"),
    CloudSync("同步与备份"),
    About("关于 SQuartor"),
}

internal fun snapGlassLevel(raw: Float): Float {
    val clamped = raw.coerceIn(0f, 1f)
    return when {
        clamped <= 0.03f -> 0f
        abs(clamped - 0.25f) <= 0.025f -> 0.25f
        abs(clamped - 0.5f) <= 0.03f -> 0.5f
        abs(clamped - 0.75f) <= 0.025f -> 0.75f
        clamped >= 0.97f -> 1f
        else -> (clamped * 100f).roundToInt() / 100f
    }
}

internal fun prewarmSettingsColdStartAssets(
    context: android.content.Context,
    @Suppress("UNUSED_PARAMETER") palette: AppPalette,
) {
    SettingsHeroBitmapCache.prewarm(context, R.drawable.settings_hero)
}
