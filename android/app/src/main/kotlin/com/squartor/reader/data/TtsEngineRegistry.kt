package com.squartor.reader.data

import androidx.compose.runtime.Immutable
import org.json.JSONObject

enum class TtsEngineKind(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val badge: String,
    val availableNow: Boolean,
) {
    System(
        id = "system",
        displayName = "系统语音引擎",
        subtitle = "零流量、离线即用，已启用双句无缝预缓冲",
        badge = "默认离线",
        availableNow = true,
    ),
    CustomAiApi(
        id = "custom_ai_api",
        displayName = "AI 语音服务（自定义 API）",
        subtitle = "预留 OpenAI / Edge / 豆包 / MiniMax 等接口，支持 1.0× 合成缓存与本地无损变速",
        badge = "接口预留",
        availableNow = false,
    );

    companion object {
        fun fromId(id: String?): TtsEngineKind =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: System
    }
}

/**
 * Persistent audiobook & TTS preferences stored in [BookRepository].
 * Note: [customApiKey] is encrypted via Android KeyStore AES-GCM before writing to disk.
 */
@Immutable
data class TtsSettings(
    val engineId: String = TtsEngineKind.System.id,
    val defaultSpeechRate: Float = 1.0f,
    val selectedVoiceName: String? = null,
    val autoAdvanceChapter: Boolean = true,
    val followHighlight: Boolean = true,
    val pauseOnHeadsetDisconnect: Boolean = true,
    val customApiEndpoint: String = "",
    val customApiKey: String = "",
    val customModelName: String = "",
    val customVoiceId: String = "",
) {
    val engineKind: TtsEngineKind get() = TtsEngineKind.fromId(engineId)

    fun toJson(): JSONObject = JSONObject().apply {
        put("engineId", engineId)
        put("defaultSpeechRate", defaultSpeechRate.toDouble())
        put("selectedVoiceName", selectedVoiceName ?: JSONObject.NULL)
        put("autoAdvanceChapter", autoAdvanceChapter)
        put("followHighlight", followHighlight)
        put("pauseOnHeadsetDisconnect", pauseOnHeadsetDisconnect)
        put("customApiEndpoint", customApiEndpoint)
        put("customApiKey", customApiKey)
        put("customModelName", customModelName)
        put("customVoiceId", customVoiceId)
    }

    companion object {
        fun fromJson(obj: JSONObject?): TtsSettings {
            if (obj == null) return TtsSettings()
            return TtsSettings(
                engineId = obj.optString("engineId", TtsEngineKind.System.id).ifBlank { TtsEngineKind.System.id },
                defaultSpeechRate = obj.optDouble("defaultSpeechRate", 1.0).toFloat().coerceIn(0.5f, 3.0f),
                selectedVoiceName = obj.optString("selectedVoiceName").takeIf { it.isNotBlank() && !obj.isNull("selectedVoiceName") },
                autoAdvanceChapter = obj.optBoolean("autoAdvanceChapter", true),
                followHighlight = obj.optBoolean("followHighlight", true),
                pauseOnHeadsetDisconnect = obj.optBoolean("pauseOnHeadsetDisconnect", true),
                customApiEndpoint = obj.optString("customApiEndpoint", ""),
                customApiKey = obj.optString("customApiKey", ""),
                customModelName = obj.optString("customModelName", ""),
                customVoiceId = obj.optString("customVoiceId", ""),
            )
        }
    }
}

/**
 * Pluggable TTS backend seam for future AI speech synthesis providers.
 *
 * Design invariant for future remote AI providers:
 * Always request synthesis at `1.0x` native speed and cache the returned audio clip per sentence
 * (`(bookId, chIdx, sentenceHash, engineId, voiceId)`), applying user speech-rate changes locally
 * via player playback-speed DSP so changing speed never re-bills API tokens.
 */
interface TtsProviderPlugin {
    val kind: TtsEngineKind
    val supportsLocalSpeedControl: Boolean get() = true
}

object TtsEngineRegistry {
    val providers: List<TtsEngineKind> = TtsEngineKind.entries
}
