package com.squartor.reader.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.TtsEngineKind
import com.squartor.reader.data.TtsEngineRegistry
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.data.TtsVoiceOption
import com.squartor.reader.model.AppPalette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun AudiobookSettingsSubPage(
    ttsSettings: TtsSettings,
    availableVoices: List<TtsVoiceOption>,
    palette: AppPalette,
    onEnsureVoicesLoaded: () -> Unit,
    onUpdateTtsSettings: (TtsSettings) -> Unit,
    onBack: () -> Unit,
) {
    val transitionSettled = LocalSettingsSubPageTransitionSettled.current
    LaunchedEffect(transitionSettled) {
        if (transitionSettled) {
            onEnsureVoicesLoaded()
        }
    }

    val view = LocalView.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    val latestSettings by rememberUpdatedState(ttsSettings)

    var endpointDraft by remember(ttsSettings.customApiEndpoint) { mutableStateOf(ttsSettings.customApiEndpoint) }
    var apiKeyDraft by remember(ttsSettings.customApiKey) { mutableStateOf(ttsSettings.customApiKey) }
    var modelDraft by remember(ttsSettings.customModelName) { mutableStateOf(ttsSettings.customModelName) }
    var voiceIdDraft by remember(ttsSettings.customVoiceId) { mutableStateOf(ttsSettings.customVoiceId) }
    var savedBanner by remember { mutableStateOf(false) }

    var isScrubbingRate by remember { mutableStateOf(false) }
    var localRate by remember { mutableFloatStateOf(ttsSettings.defaultSpeechRate.coerceIn(0.75f, 2.0f)) }

    LaunchedEffect(ttsSettings.defaultSpeechRate) {
        if (!isScrubbingRate) {
            localRate = ttsSettings.defaultSpeechRate.coerceIn(0.75f, 2.0f)
        }
    }
    LaunchedEffect(savedBanner) {
        if (savedBanner) {
            delay(1800L)
            savedBanner = false
        }
    }

    val topRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
    val bottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }
    val engineOptions = remember {
        TtsEngineRegistry.providers.map { it to it.displayName }
    }
    val voiceOptions = remember(availableVoices) {
        buildList<Pair<String?, String>> {
            add(null to "跟随系统默认语音")
            availableVoices.forEach { voice ->
                add(voice.name to voice.displayName)
            }
        }
    }
    val selectedVoiceDisplay = remember(voiceOptions, ttsSettings.selectedVoiceName) {
        voiceOptions.firstOrNull { it.first == ttsSettings.selectedVoiceName }?.second ?: "跟随系统默认语音"
    }

    fun snapSpeechRate(raw: Float): Float {
        val clamped = raw.coerceIn(0.75f, 2.0f)
        return ((clamped / 0.25f).roundToInt() * 0.25f).coerceIn(0.75f, 2.0f)
    }

    SubPageScaffold(
        title = "听书与语音",
        palette = palette,
        onBack = onBack,
    ) {
        // 分组 1：引擎、音色与倍速（原 3 张独立卡片精简合一）
        IosSettingsSection(
            header = "引擎与音色",
            footer = ttsSettings.engineKind.subtitle,
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "语音引擎",
                options = engineOptions,
                selected = ttsSettings.engineKind,
                palette = palette,
                rowShape = topRowShape,
                onSelect = { provider ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateTtsSettings(latestSettings.copy(engineId = provider.id))
                },
            )
            SettingsRowDivider(palette)
            SettingsPickerRow(
                title = "系统默认音色",
                options = voiceOptions,
                selected = ttsSettings.selectedVoiceName,
                valueOverride = selectedVoiceDisplay,
                palette = palette,
                useScrollableModalThreshold = 5,
                onSelect = { voiceName ->
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onUpdateTtsSettings(latestSettings.copy(selectedVoiceName = voiceName))
                },
            )
            SettingsRowDivider(palette)
            SettingsPillSliderRow(
                title = "默认朗读倍速",
                value = localRate,
                valueRange = 0.75f..2.0f,
                valueLabel = formatSettingsSpeedRate(localRate),
                palette = palette,
                sliderContentDescription = "默认朗读倍速",
                onValueChange = { raw ->
                    isScrubbingRate = true
                    val next = snapSpeechRate(raw)
                    if (abs(next - localRate) > 0.01f) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    localRate = next
                },
                onValueChangeFinished = {
                    isScrubbingRate = false
                    val committed = snapSpeechRate(localRate)
                    if (abs(committed - latestSettings.defaultSpeechRate) > 0.01f) {
                        onUpdateTtsSettings(latestSettings.copy(defaultSpeechRate = committed))
                    }
                },
            )
        }

        // 条件分组：AI 语音接口（仅选择自定义 AI 引擎时平滑展开）
        AnimatedVisibility(
            visible = ttsSettings.engineKind == TtsEngineKind.CustomAiApi,
            enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
            exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
        ) {
            IosSettingsSection(
                header = "AI 语音接口",
                footer = "凭证仅在本地加密保存，未启用时将自动回退系统语音。",
                palette = palette,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                InsetGlassTextFieldRow(
                    label = "接口地址",
                    value = endpointDraft,
                    placeholder = "https://api.example.com/v1/audio/speech",
                    onValueChange = { endpointDraft = it },
                    palette = palette,
                )
                SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
                InsetGlassTextFieldRow(
                    label = "API Key",
                    value = apiKeyDraft,
                    placeholder = "sk-...",
                    onValueChange = { apiKeyDraft = it },
                    palette = palette,
                    visualTransformation = PasswordVisualTransformation(),
                )
                SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
                InsetGlassTextFieldRow(
                    label = "模型",
                    value = modelDraft,
                    placeholder = "tts-1 / speech-02",
                    onValueChange = { modelDraft = it },
                    palette = palette,
                )
                SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
                InsetGlassTextFieldRow(
                    label = "音色 ID",
                    value = voiceIdDraft,
                    placeholder = "alloy / custom_voice",
                    onValueChange = { voiceIdDraft = it },
                    palette = palette,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (savedBanner) "已加密保存配置" else "未就绪时自动回退系统语音",
                        color = if (savedBanner) accentPalette.accentText else palette.muted,
                        fontSize = 12.sp,
                    )
                    Ios27GlassCapsuleButton(
                        text = "保存配置",
                        palette = accentPalette,
                        compact = true,
                        prominent = true,
                        onClick = {
                            onUpdateTtsSettings(
                                latestSettings.copy(
                                    customApiEndpoint = endpointDraft.trim(),
                                    customApiKey = apiKeyDraft.trim(),
                                    customModelName = modelDraft.trim(),
                                    customVoiceId = voiceIdDraft.trim(),
                                ),
                            )
                            savedBanner = true
                        },
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // 分组 2：播放体验
        IosSettingsSection(
            header = "播放体验",
            footer = "控制章节衔接、跟读定位及外设音频行为",
            palette = palette,
        ) {
            SettingsToggleRow(
                title = "章节读完自动连播下一章",
                checked = ttsSettings.autoAdvanceChapter,
                palette = palette,
                rowShape = topRowShape,
                onCheckedChange = { onUpdateTtsSettings(latestSettings.copy(autoAdvanceChapter = it)) },
            )
            SettingsRowDivider(palette)
            SettingsToggleRow(
                title = "跟读高亮并自动翻页",
                checked = ttsSettings.followHighlight,
                palette = palette,
                onCheckedChange = { onUpdateTtsSettings(latestSettings.copy(followHighlight = it)) },
            )
            SettingsRowDivider(palette)
            SettingsToggleRow(
                title = "蓝牙或耳机断开时自动暂停",
                checked = ttsSettings.pauseOnHeadsetDisconnect,
                palette = palette,
                rowShape = bottomRowShape,
                onCheckedChange = { onUpdateTtsSettings(latestSettings.copy(pauseOnHeadsetDisconnect = it)) },
            )
        }
    }
}

internal fun formatSettingsSpeedRate(rate: Float): String {
    val hundredths = (rate * 100f).roundToInt()
    return when {
        hundredths % 100 == 0 -> "${hundredths / 100}.0×"
        hundredths % 10 == 0 -> "${hundredths / 100}.${(hundredths % 100) / 10}×"
        else -> String.format(java.util.Locale.US, "%.2f×", rate)
    }
}
