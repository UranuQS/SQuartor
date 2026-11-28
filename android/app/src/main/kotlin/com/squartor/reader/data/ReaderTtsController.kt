package com.squartor.reader.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

@Immutable
data class TtsVoiceOption(
    val name: String,
    val displayName: String,
    val localeTag: String,
)

@Immutable
data class TtsPlaybackState(
    val active: Boolean = false,
    val isPlaying: Boolean = false,
    val chapterIndex: Int = 0,
    val sentenceIndex: Int = 0,
    val totalSentences: Int = 0,
    val activeStartCharOffset: Int = -1,
    val activeEndCharOffset: Int = -1,
    val speechRate: Float = 1.0f,
    val sleepTimerMinutes: Int? = null,
    val sleepAtChapterEnd: Boolean = false,
    val followHighlight: Boolean = true,
    val selectedVoiceName: String? = null,
    val availableVoices: List<TtsVoiceOption> = emptyList(),
)

internal data class TtsSentenceSpan(
    val text: String,
    val startOffset: Int,
    val endOffset: Int,
)

/**
 * Wraps Android [TextToSpeech] with sentence-level character offset tracking,
 * [AudioManager] audio focus handling, `ACTION_AUDIO_BECOMING_NOISY` headset unplug pause,
 * voice selection, speech rate control, and sleep timer support.
 */
class ReaderTtsController(
    context: Context,
    private val onSentenceAdvanced: (chapterIdx: Int, startOffset: Int, endOffset: Int) -> Unit,
    private val onChapterFinished: (chapterIdx: Int) -> Unit,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsInitializing = false
    private var ttsReady = false
    private var pendingStartAfterInit = false

    private var currentChapterIndex = 0
    private var sentences: List<TtsSentenceSpan> = emptyList()
    private var currentSentenceIndex = 0
    private var sessionToken = AtomicInteger(0)
    private var pausedByAudioFocus = false
    private var sleepTimerJob: Job? = null
    private var noisyReceiverRegistered = false
    private var focusRequest: AudioFocusRequest? = null

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        scope.launch {
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    pausedByAudioFocus = false
                    pauseInternal()
                }

                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    if (_state.value.isPlaying) {
                        pausedByAudioFocus = true
                        pauseInternal()
                    }
                }

                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (pausedByAudioFocus && _state.value.active && !_state.value.isPlaying) {
                        pausedByAudioFocus = false
                        resumeCurrentSentence()
                    }
                }
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                scope.launch {
                    pausedByAudioFocus = false
                    pauseInternal()
                }
            }
        }
    }

    fun startChapter(
        chapterIndex: Int,
        chapterPlainText: String,
        startCharOffset: Int = 0,
    ) {
        val parsed = splitSentences(chapterPlainText)
        currentChapterIndex = chapterIndex
        sentences = parsed
        sessionToken.incrementAndGet()

        if (parsed.isEmpty()) {
            _state.value = _state.value.copy(
                active = true,
                isPlaying = false,
                chapterIndex = chapterIndex,
                sentenceIndex = 0,
                totalSentences = 0,
                activeStartCharOffset = -1,
                activeEndCharOffset = -1,
            )
            onChapterFinished(chapterIndex)
            return
        }

        val targetIdx = if (startCharOffset <= 0) {
            0
        } else {
            parsed.indexOfFirst { it.endOffset > startCharOffset }.let { if (it >= 0) it else 0 }
        }
        currentSentenceIndex = targetIdx
        val firstSpan = parsed[targetIdx]

        _state.value = _state.value.copy(
            active = true,
            isPlaying = true,
            chapterIndex = chapterIndex,
            sentenceIndex = targetIdx,
            totalSentences = parsed.size,
            activeStartCharOffset = firstSpan.startOffset,
            activeEndCharOffset = firstSpan.endOffset,
        )

        ensureTtsInitialized()
        if (ttsReady) {
            speakCurrentSentence()
        } else {
            pendingStartAfterInit = true
        }
    }

    fun togglePlayPause() {
        val cur = _state.value
        if (!cur.active || sentences.isEmpty()) return
        if (cur.isPlaying) {
            pausedByAudioFocus = false
            pauseInternal()
        } else {
            pausedByAudioFocus = false
            resumeCurrentSentence()
        }
    }

    fun stop() {
        sessionToken.incrementAndGet()
        pendingStartAfterInit = false
        pausedByAudioFocus = false
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        unregisterNoisyReceiver()
        abandonAudioFocus()
        runCatching { tts?.stop() }
        sentences = emptyList()
        currentSentenceIndex = 0
        _state.value = _state.value.copy(
            active = false,
            isPlaying = false,
            sentenceIndex = 0,
            totalSentences = 0,
            activeStartCharOffset = -1,
            activeEndCharOffset = -1,
            sleepTimerMinutes = null,
            sleepAtChapterEnd = false,
        )
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 3.0f)
        _state.value = _state.value.copy(speechRate = clamped)
        runCatching { tts?.setSpeechRate(clamped) }
        if (_state.value.isPlaying && ttsReady) {
            speakCurrentSentence()
        }
    }

    fun setSleepTimer(
        minutes: Int?,
        atChapterEnd: Boolean = false,
    ) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val safeMinutes = minutes?.takeIf { it > 0 }
        _state.value = _state.value.copy(
            sleepTimerMinutes = safeMinutes,
            sleepAtChapterEnd = atChapterEnd,
        )
        if (safeMinutes != null) {
            sleepTimerJob = scope.launch {
                delay(safeMinutes * 60_000L)
                stop()
            }
        }
    }

    fun setFollowHighlight(enabled: Boolean) {
        _state.value = _state.value.copy(followHighlight = enabled)
    }

    fun selectVoice(voiceName: String?) {
        _state.value = _state.value.copy(selectedVoiceName = voiceName)
        applySelectedVoice(voiceName)
        if (_state.value.isPlaying && ttsReady) {
            speakCurrentSentence()
        }
    }

    fun release() {
        stop()
        scope.cancel()
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        ttsInitializing = false
    }

    private fun ensureTtsInitialized() {
        if (ttsReady || ttsInitializing) return
        ttsInitializing = true
        runCatching {
            val engine = TextToSpeech(appContext) { status ->
                scope.launch {
                    ttsInitializing = false
                    if (status == TextToSpeech.SUCCESS) {
                        val activeTts = tts ?: return@launch
                        ttsReady = true
                        configureTtsEngine(activeTts)
                        if (pendingStartAfterInit && _state.value.isPlaying) {
                            pendingStartAfterInit = false
                            speakCurrentSentence()
                        }
                    } else {
                        ttsReady = false
                        pendingStartAfterInit = false
                        _state.value = _state.value.copy(isPlaying = false)
                    }
                }
            }
            tts = engine
        }.onFailure {
            ttsInitializing = false
            ttsReady = false
        }
    }

    private fun configureTtsEngine(engine: TextToSpeech) {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            engine.setAudioAttributes(attrs)
        }
        runCatching { engine.setSpeechRate(_state.value.speechRate) }
        runCatching {
            val locale = Locale.getDefault()
            if (engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = locale
            } else if (engine.isLanguageAvailable(Locale.SIMPLIFIED_CHINESE) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = Locale.SIMPLIFIED_CHINESE
            }
        }
        runCatching {
            val voices = engine.voices?.sortedWith(
                compareBy<android.speech.tts.Voice>(
                    { !it.locale.language.equals(Locale.getDefault().language, ignoreCase = true) },
                    { it.isNetworkConnectionRequired },
                    { it.name },
                ),
            )?.take(32)?.map { v ->
                val langLabel = v.locale.displayName.takeIf { it.isNotBlank() } ?: v.locale.toLanguageTag()
                val shortName = v.name.substringAfterLast('-').substringAfterLast('#').ifBlank { v.name }
                TtsVoiceOption(
                    name = v.name,
                    displayName = "$langLabel ($shortName)",
                    localeTag = v.locale.toLanguageTag(),
                )
            } ?: emptyList()
            _state.value = _state.value.copy(availableVoices = voices)
        }
        applySelectedVoice(_state.value.selectedVoiceName)

        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val (token, chIdx, sIdx) = parseUtteranceId(utteranceId) ?: return
                    scope.launch {
                        if (token != sessionToken.get()) return@launch
                        val span = sentences.getOrNull(sIdx) ?: return@launch
                        currentSentenceIndex = sIdx
                        _state.value = _state.value.copy(
                            chapterIndex = chIdx,
                            sentenceIndex = sIdx,
                            activeStartCharOffset = span.startOffset,
                            activeEndCharOffset = span.endOffset,
                        )
                        onSentenceAdvanced(chIdx, span.startOffset, span.endOffset)
                    }
                }

                override fun onDone(utteranceId: String?) {
                    val (token, chIdx, sIdx) = parseUtteranceId(utteranceId) ?: return
                    scope.launch {
                        if (token != sessionToken.get() || !_state.value.isPlaying) return@launch
                        val nextIdx = sIdx + 1
                        if (nextIdx < sentences.size) {
                            currentSentenceIndex = nextIdx
                            speakCurrentSentence()
                        } else if (_state.value.sleepAtChapterEnd) {
                            stop()
                        } else {
                            onChapterFinished(chIdx)
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    onError(utteranceId, -1)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    val (token, _, _) = parseUtteranceId(utteranceId) ?: return
                    scope.launch {
                        if (token == sessionToken.get()) {
                            _state.value = _state.value.copy(isPlaying = false)
                            unregisterNoisyReceiver()
                            abandonAudioFocus()
                        }
                    }
                }
            },
        )
    }

    private fun applySelectedVoice(voiceName: String?) {
        val engine = tts ?: return
        if (voiceName.isNullOrBlank()) return
        runCatching {
            val target = engine.voices?.firstOrNull { it.name == voiceName }
            if (target != null) {
                engine.voice = target
            }
        }
    }

    private fun resumeCurrentSentence() {
        if (sentences.isEmpty()) return
        currentSentenceIndex = currentSentenceIndex.coerceIn(0, sentences.lastIndex)
        val span = sentences[currentSentenceIndex]
        _state.value = _state.value.copy(
            active = true,
            isPlaying = true,
            sentenceIndex = currentSentenceIndex,
            activeStartCharOffset = span.startOffset,
            activeEndCharOffset = span.endOffset,
        )
        ensureTtsInitialized()
        if (ttsReady) {
            speakCurrentSentence()
        } else {
            pendingStartAfterInit = true
        }
    }

    private fun pauseInternal() {
        sessionToken.incrementAndGet()
        pendingStartAfterInit = false
        unregisterNoisyReceiver()
        abandonAudioFocus()
        runCatching { tts?.stop() }
        if (_state.value.isPlaying) {
            _state.value = _state.value.copy(isPlaying = false)
        }
    }

    private fun speakCurrentSentence() {
        val engine = tts ?: return
        val span = sentences.getOrNull(currentSentenceIndex) ?: return
        if (!requestAudioFocus()) {
            _state.value = _state.value.copy(isPlaying = false)
            return
        }
        registerNoisyReceiver()

        val token = sessionToken.incrementAndGet()
        val utteranceId = "sq_tts_${token}_${currentChapterIndex}_${currentSentenceIndex}"
        _state.value = _state.value.copy(
            active = true,
            isPlaying = true,
            chapterIndex = currentChapterIndex,
            sentenceIndex = currentSentenceIndex,
            totalSentences = sentences.size,
            activeStartCharOffset = span.startOffset,
            activeEndCharOffset = span.endOffset,
        )
        runCatching {
            engine.speak(span.text, TextToSpeech.QUEUE_FLUSH, Bundle.EMPTY, utteranceId)
        }.onFailure {
            _state.value = _state.value.copy(isPlaying = false)
        }
    }

    private fun parseUtteranceId(id: String?): Triple<Int, Int, Int>? {
        if (id == null || !id.startsWith("sq_tts_")) return null
        val parts = id.split('_')
        if (parts.size != 5) return null
        val token = parts[2].toIntOrNull() ?: return null
        val chIdx = parts[3].toIntOrNull() ?: return null
        val sIdx = parts[4].toIntOrNull() ?: return null
        return Triple(token, chIdx, sIdx)
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(audioFocusListener)
            .build()
            .also { focusRequest = it }
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        val req = focusRequest ?: return
        runCatching { am.abandonAudioFocusRequest(req) }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(noisyReceiver, filter)
            }
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { appContext.unregisterReceiver(noisyReceiver) }
        noisyReceiverRegistered = false
    }

    companion object {
        private const val MAX_SENTENCE_CHARS = 180
        private val strongTerminators = charArrayOf('。', '！', '？', '；', '\n', '!', '?', ';')
        private val closingQuotes = charArrayOf('”', '」', '』', '"', '’', '\'')
        private val softClauses = charArrayOf('，', '、', ',')

        internal fun splitSentences(
            chapterPlainText: String,
            baseOffset: Int = 0,
        ): List<TtsSentenceSpan> {
            if (chapterPlainText.isBlank()) return emptyList()
            val out = mutableListOf<TtsSentenceSpan>()
            val len = chapterPlainText.length
            var segStart = 0

            fun emitSegment(rawStart: Int, rawEnd: Int) {
                var s = rawStart
                var e = rawEnd
                while (s < e && chapterPlainText[s].isWhitespace()) s++
                while (e > s && chapterPlainText[e - 1].isWhitespace()) e--
                if (s >= e) return
                val text = chapterPlainText.substring(s, e)
                if (text.any { !it.isWhitespace() && it != '\u3000' }) {
                    out.add(
                        TtsSentenceSpan(
                            text = text,
                            startOffset = baseOffset + s,
                            endOffset = baseOffset + e,
                        ),
                    )
                }
            }

            var i = 0
            while (i < len) {
                val ch = chapterPlainText[i]
                val isStrong = ch in strongTerminators ||
                    (ch == '.' && !(i > 0 && chapterPlainText[i - 1].isDigit() && i + 1 < len && chapterPlainText[i + 1].isDigit()))
                if (isStrong) {
                    var end = i + 1
                    while (end < len && chapterPlainText[end] in closingQuotes) {
                        end++
                    }
                    emitSegment(segStart, end)
                    segStart = end
                    i = end
                    continue
                }
                if (i - segStart >= MAX_SENTENCE_CHARS && ch in softClauses) {
                    val end = i + 1
                    emitSegment(segStart, end)
                    segStart = end
                    i = end
                    continue
                }
                i++
            }
            if (segStart < len) {
                emitSegment(segStart, len)
            }
            return out
        }
    }
}
