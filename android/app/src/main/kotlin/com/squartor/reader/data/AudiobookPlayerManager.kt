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
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.cleanBookTitle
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
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

@Immutable
data class AudiobookPlaybackState(
    val active: Boolean = false,
    val isPlaying: Boolean = false,
    val hasStartedPlayback: Boolean = false,
    val isLoading: Boolean = false,
    val book: BookEntry? = null,
    val chapterIndex: Int = 0,
    val chapterTitle: String = "",
    val chapterCount: Int = 0,
    val sentences: List<AudiobookSentence> = emptyList(),
    val sentenceIndex: Int = 0,
    val activeStartCharOffset: Int = -1,
    val activeEndCharOffset: Int = -1,
    val speechRate: Float = 1.0f,
    val sleepTimerMinutes: Int? = null,
    val sleepTimerRemainingSec: Int? = null,
    val sleepAtChapterEnd: Boolean = false,
    val followHighlight: Boolean = true,
    val autoAdvanceChapter: Boolean = true,
    val selectedVoiceName: String? = null,
    val availableVoices: List<TtsVoiceOption> = emptyList(),
    val engineKind: TtsEngineKind = TtsEngineKind.System,
    val errorMessage: String? = null,
) {
    val totalSentences: Int get() = sentences.size
    val currentSentence: AudiobookSentence? get() = sentences.getOrNull(sentenceIndex)

    fun toTtsPlaybackStateFor(bookId: String): TtsPlaybackState {
        if (!active || (!isPlaying && !hasStartedPlayback) || book?.id != bookId) {
            return TtsPlaybackState(
                speechRate = speechRate,
                followHighlight = followHighlight,
                selectedVoiceName = selectedVoiceName,
                availableVoices = availableVoices,
            )
        }
        return TtsPlaybackState(
            active = true,
            isPlaying = isPlaying,
            chapterIndex = chapterIndex,
            sentenceIndex = sentenceIndex,
            totalSentences = sentences.size,
            activeStartCharOffset = activeStartCharOffset,
            activeEndCharOffset = activeEndCharOffset,
            speechRate = speechRate,
            sleepTimerMinutes = sleepTimerMinutes,
            sleepAtChapterEnd = sleepAtChapterEnd,
            followHighlight = followHighlight,
            selectedVoiceName = selectedVoiceName,
            availableVoices = availableVoices,
        )
    }
}

/**
 * App-wide Audiobook playback engine powering:
 * - Zero-gap System TTS playback using 2-sentence lookahead `QUEUE_ADD` pipelining
 * - Decoupled background chapter loading & auto-advance via [ChapterTextProvider]
 * - Foreground [AudiobookPlaybackService] + native [android.media.session.MediaSession]
 *   for lockscreen artwork, notification actions, and Bluetooth headphone buttons
 * - AudioFocus + `ACTION_AUDIO_BECOMING_NOISY` pause + sleep timer countdown
 * - Listening-duration session reporting callback
 */
class AudiobookPlayerManager(
    context: Context,
    private val onRecordListeningSlice: (bookId: String, startEpochMs: Long, endEpochMs: Long, durationSec: Int) -> Unit = { _, _, _, _ -> },
    private val onChapterProgressChanged: (bookId: String, chapterIndex: Int) -> Unit = { _, _ -> },
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(AudiobookPlaybackState())
    val state: StateFlow<AudiobookPlaybackState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsInitializing = false
    private var ttsReady = false
    private var pendingStartAfterInit = false
    private var pendingAutoPlayAfterLoad = false

    private var currentBook: BookEntry? = null
    private var currentChapterIndex = 0
    private var currentSentences: List<AudiobookSentence> = emptyList()
    private var currentSentenceIndex = 0
    private var queuedUpToIndex = -1

    private val sessionToken = AtomicInteger(0)
    private var pausedByAudioFocus = false
    private var pauseOnHeadsetDisconnect = true
    private var noisyReceiverRegistered = false
    private var focusRequest: AudioFocusRequest? = null

    private var loadChapterJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var listeningTickJob: Job? = null

    private val isRobolectric = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)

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
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && pauseOnHeadsetDisconnect) {
                scope.launch {
                    pausedByAudioFocus = false
                    pauseInternal()
                }
            }
        }
    }

    init {
        AudiobookPlaybackService.actionBridge = object : AudiobookPlaybackService.ActionBridge {
            override fun onPlay() {
                scope.launch { play() }
            }

            override fun onPause() {
                scope.launch { pause() }
            }

            override fun onTogglePlayPause() {
                scope.launch { togglePlayPause() }
            }

            override fun onPrevSentence() {
                scope.launch { skipSentence(-1) }
            }

            override fun onNextSentence() {
                scope.launch { skipSentence(+1) }
            }

            override fun onStop() {
                scope.launch { stop() }
            }
        }
    }

    fun applySettings(settings: TtsSettings) {
        pauseOnHeadsetDisconnect = settings.pauseOnHeadsetDisconnect
        val clampedRate = settings.defaultSpeechRate.coerceIn(0.5f, 3.0f)
        _state.value = _state.value.copy(
            speechRate = clampedRate,
            selectedVoiceName = settings.selectedVoiceName,
            followHighlight = settings.followHighlight,
            autoAdvanceChapter = settings.autoAdvanceChapter,
            engineKind = settings.engineKind,
        )
        runCatching { tts?.setSpeechRate(clampedRate) }
        applySelectedVoice(settings.selectedVoiceName)
        if (_state.value.active && _state.value.isPlaying && ttsReady) {
            restartPipelineFrom(currentSentenceIndex)
        }
    }

    fun ensureVoicesLoaded() {
        if (!isRobolectric) {
            ensureTtsInitialized()
        }
    }

    fun startBook(
        book: BookEntry,
        chapterIndex: Int,
        startCharOffset: Int = 0,
        preloadedLogicalText: String? = null,
        autoPlay: Boolean = true,
    ) {
        val safeCh = if (book.chapters.isEmpty()) 0 else chapterIndex.coerceIn(0, book.chapters.lastIndex)
        val sameBookAndChapter = currentBook?.id == book.id &&
            currentChapterIndex == safeCh &&
            currentSentences.isNotEmpty()
        val reusableSentences = if (sameBookAndChapter) currentSentences else emptyList()

        currentBook = book
        currentChapterIndex = safeCh
        val launchToken = sessionToken.incrementAndGet()
        loadChapterJob?.cancel()
        pendingAutoPlayAfterLoad = false
        if (!autoPlay) {
            runCatching { tts?.stop() }
            pendingStartAfterInit = false
            stopListeningTicker()
        }

        val chTitle = book.chapters.getOrNull(safeCh)?.title?.ifBlank { "第 ${safeCh + 1} 章" } ?: "正文"
        _state.value = _state.value.copy(
            active = true,
            isPlaying = autoPlay,
            hasStartedPlayback = _state.value.hasStartedPlayback || autoPlay,
            isLoading = preloadedLogicalText.isNullOrBlank() && reusableSentences.isEmpty(),
            book = book,
            chapterIndex = safeCh,
            chapterTitle = chTitle,
            chapterCount = book.chapters.size.coerceAtLeast(1),
            errorMessage = null,
        )

        // Same book + same chapter already parsed: zero re-splitting on main thread (<0.1ms)
        if (reusableSentences.isNotEmpty()) {
            applyParsedChapterSentences(
                book = book,
                chapterIndex = safeCh,
                chapterTitle = chTitle,
                parsed = reusableSentences,
                startCharOffset = startCharOffset,
                autoPlay = autoPlay,
            )
            return
        }

        // Preloaded text: offload ChapterTextProvider.splitSentences to Dispatchers.Default so
        // Frame 0 of the Apple Music expand animation never blocks the main thread.
        if (!preloadedLogicalText.isNullOrBlank()) {
            loadChapterJob = scope.launch {
                val parsed = withContext(Dispatchers.Default) {
                    ChapterTextProvider.splitSentences(preloadedLogicalText)
                }
                if (sessionToken.get() != launchToken ||
                    currentBook?.id != book.id ||
                    currentChapterIndex != safeCh ||
                    !_state.value.active
                ) {
                    return@launch
                }
                val shouldPlay = autoPlay || pendingAutoPlayAfterLoad
                pendingAutoPlayAfterLoad = false
                applyParsedChapterSentences(
                    book = book,
                    chapterIndex = safeCh,
                    chapterTitle = chTitle,
                    parsed = parsed,
                    startCharOffset = startCharOffset,
                    autoPlay = shouldPlay,
                )
            }
            return
        }

        loadChapterJob = scope.launch {
            val loadedText = runCatching {
                ChapterTextProvider.loadChapterLogicalText(book, safeCh)
            }.getOrDefault("")
            val parsed = withContext(Dispatchers.Default) {
                ChapterTextProvider.splitSentences(loadedText)
            }
            if (sessionToken.get() != launchToken ||
                currentBook?.id != book.id ||
                currentChapterIndex != safeCh ||
                !_state.value.active
            ) {
                return@launch
            }
            val shouldPlay = autoPlay || pendingAutoPlayAfterLoad
            pendingAutoPlayAfterLoad = false
            applyParsedChapterSentences(
                book = book,
                chapterIndex = safeCh,
                chapterTitle = chTitle,
                parsed = parsed,
                startCharOffset = startCharOffset,
                autoPlay = shouldPlay,
            )
        }
    }

    private fun applyParsedChapterSentences(
        book: BookEntry,
        chapterIndex: Int,
        chapterTitle: String,
        parsed: List<AudiobookSentence>,
        startCharOffset: Int,
        autoPlay: Boolean,
    ) {
        currentSentences = parsed
        queuedUpToIndex = -1

        if (parsed.isEmpty()) {
            // Skip cover / pure-illustration chapters gracefully even when opening paused (autoPlay = false)
            if (_state.value.autoAdvanceChapter && chapterIndex + 1 < book.chapters.size) {
                loadAndStartChapter(book, chapterIndex + 1, startAtEnd = false, autoPlay = autoPlay, emptySkipCount = 1)
            } else {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isPlaying = false,
                    sentences = emptyList(),
                    sentenceIndex = 0,
                    activeStartCharOffset = -1,
                    activeEndCharOffset = -1,
                    errorMessage = "本章无可朗读文字内容",
                )
                stopListeningTicker()
                syncServiceState()
            }
            return
        }

        val targetIdx = if (startCharOffset <= 0) {
            0
        } else {
            parsed.indexOfFirst { it.endOffset > startCharOffset }.let { if (it >= 0) it else 0 }
        }
        currentSentenceIndex = targetIdx
        val span = parsed[targetIdx]

        _state.value = _state.value.copy(
            active = true,
            isPlaying = autoPlay,
            hasStartedPlayback = _state.value.hasStartedPlayback || autoPlay,
            isLoading = false,
            book = book,
            chapterIndex = chapterIndex,
            chapterTitle = chapterTitle,
            chapterCount = book.chapters.size.coerceAtLeast(1),
            sentences = parsed,
            sentenceIndex = targetIdx,
            activeStartCharOffset = span.startOffset,
            activeEndCharOffset = span.endOffset,
            errorMessage = null,
        )
        onChapterProgressChanged(book.id, chapterIndex)

        if (autoPlay) {
            ensureTtsInitialized()
            if (ttsReady) {
                restartPipelineFrom(targetIdx)
            } else {
                pendingStartAfterInit = true
            }
            startListeningTicker()
        } else {
            ensureVoicesLoaded()
            stopListeningTicker()
        }
        syncServiceState()
    }

    private fun loadAndStartChapter(
        book: BookEntry,
        targetChapterIndex: Int,
        startAtEnd: Boolean,
        autoPlay: Boolean,
        emptySkipCount: Int = 0,
    ) {
        val safeCh = targetChapterIndex.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0))
        currentBook = book
        currentChapterIndex = safeCh
        sessionToken.incrementAndGet()
        runCatching { tts?.stop() }
        queuedUpToIndex = -1
        loadChapterJob?.cancel()

        val chTitle = book.chapters.getOrNull(safeCh)?.title?.ifBlank { "第 ${safeCh + 1} 章" } ?: "正文"
        _state.value = _state.value.copy(
            isLoading = true,
            isPlaying = autoPlay || pendingAutoPlayAfterLoad,
            chapterIndex = safeCh,
            chapterTitle = chTitle,
            errorMessage = null,
        )
        syncServiceState()

        loadChapterJob = scope.launch {
            val loadedText = runCatching {
                ChapterTextProvider.loadChapterLogicalText(book, safeCh)
            }.getOrDefault("")
            val parsed = withContext(Dispatchers.Default) {
                ChapterTextProvider.splitSentences(loadedText)
            }
            if (currentBook?.id != book.id || currentChapterIndex != safeCh || !_state.value.active) return@launch
            val shouldPlay = autoPlay || pendingAutoPlayAfterLoad
            if (parsed.isEmpty()) {
                val nextDelta = if (startAtEnd) -1 else +1
                val nextCh = safeCh + nextDelta
                if (_state.value.autoAdvanceChapter && emptySkipCount < 8 && nextCh in book.chapters.indices) {
                    loadAndStartChapter(
                        book = book,
                        targetChapterIndex = nextCh,
                        startAtEnd = startAtEnd,
                        autoPlay = shouldPlay,
                        emptySkipCount = emptySkipCount + 1,
                    )
                } else {
                    pendingAutoPlayAfterLoad = false
                    _state.value = _state.value.copy(
                        isLoading = false,
                        isPlaying = false,
                        sentences = emptyList(),
                        sentenceIndex = 0,
                        errorMessage = "本章无可朗读文字内容",
                    )
                    stopListeningTicker()
                    syncServiceState()
                }
                return@launch
            }
            pendingAutoPlayAfterLoad = false
            val startOff = if (startAtEnd) parsed.last().startOffset else 0
            applyParsedChapterSentences(book, safeCh, chTitle, parsed, startOff, autoPlay = shouldPlay)
        }
    }

    fun play() {
        val cur = _state.value
        if (!cur.active) return
        if (currentSentences.isEmpty()) {
            if (cur.isLoading) {
                pendingAutoPlayAfterLoad = true
                _state.value = cur.copy(isPlaying = true, hasStartedPlayback = true)
            }
            return
        }
        if (!cur.isPlaying) {
            pausedByAudioFocus = false
            resumeCurrentSentence()
        }
    }

    fun pause() {
        pendingAutoPlayAfterLoad = false
        if (_state.value.isPlaying) {
            pausedByAudioFocus = false
            pauseInternal()
        }
    }

    fun togglePlayPause() {
        val cur = _state.value
        if (!cur.active) return
        if (cur.isPlaying) {
            pendingAutoPlayAfterLoad = false
            pausedByAudioFocus = false
            pauseInternal()
        } else if (currentSentences.isNotEmpty()) {
            pausedByAudioFocus = false
            resumeCurrentSentence()
        } else if (cur.isLoading) {
            pendingAutoPlayAfterLoad = true
            _state.value = cur.copy(isPlaying = true, hasStartedPlayback = true)
        }
    }

    fun seekToSentence(sentenceIndex: Int) {
        val cur = _state.value
        if (!cur.active || currentSentences.isEmpty()) return
        val clamped = sentenceIndex.coerceIn(0, currentSentences.lastIndex)
        currentSentenceIndex = clamped
        val span = currentSentences[clamped]
        _state.value = cur.copy(
            sentenceIndex = clamped,
            activeStartCharOffset = span.startOffset,
            activeEndCharOffset = span.endOffset,
        )
        if (cur.isPlaying) {
            ensureTtsInitialized()
            if (ttsReady) {
                restartPipelineFrom(clamped)
            } else {
                pendingStartAfterInit = true
            }
        }
    }

    fun skipSentence(delta: Int) {
        val cur = _state.value
        val book = currentBook ?: return
        if (!cur.active || delta == 0) return
        if (currentSentences.isEmpty()) {
            skipChapter(if (delta > 0) +1 else -1)
            return
        }
        val target = currentSentenceIndex + delta
        when {
            target in currentSentences.indices -> seekToSentence(target)
            target >= currentSentences.size && currentChapterIndex + 1 < book.chapters.size -> {
                loadAndStartChapter(book, currentChapterIndex + 1, startAtEnd = false, autoPlay = cur.isPlaying)
            }
            target < 0 && currentChapterIndex > 0 -> {
                loadAndStartChapter(book, currentChapterIndex - 1, startAtEnd = true, autoPlay = cur.isPlaying)
            }
        }
    }

    fun skipChapter(delta: Int) {
        val cur = _state.value
        val book = currentBook ?: return
        if (!cur.active || delta == 0) return
        val nextCh = currentChapterIndex + delta
        if (nextCh in book.chapters.indices) {
            loadAndStartChapter(book, nextCh, startAtEnd = false, autoPlay = cur.isPlaying)
        }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 3.0f)
        _state.value = _state.value.copy(speechRate = clamped)
        runCatching { tts?.setSpeechRate(clamped) }
        if (_state.value.isPlaying && ttsReady) {
            restartPipelineFrom(currentSentenceIndex)
        }
        if (_state.value.active) {
            syncServiceState()
        }
    }

    fun setSleepTimer(
        minutes: Int?,
        atChapterEnd: Boolean = false,
    ) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val safeMinutes = minutes?.takeIf { it > 0 }
        val totalSec = safeMinutes?.let { it * 60 }
        _state.value = _state.value.copy(
            sleepTimerMinutes = safeMinutes,
            sleepTimerRemainingSec = totalSec,
            sleepAtChapterEnd = atChapterEnd,
        )
        if (totalSec != null) {
            sleepTimerJob = scope.launch {
                var remaining = totalSec
                while (remaining > 0) {
                    delay(1000L)
                    remaining--
                    _state.value = _state.value.copy(sleepTimerRemainingSec = remaining)
                }
                pauseInternal()
                _state.value = _state.value.copy(
                    sleepTimerMinutes = null,
                    sleepTimerRemainingSec = null,
                    sleepAtChapterEnd = false,
                )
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
            restartPipelineFrom(currentSentenceIndex)
        }
    }

    fun stop() {
        sessionToken.incrementAndGet()
        loadChapterJob?.cancel()
        loadChapterJob = null
        pendingStartAfterInit = false
        pendingAutoPlayAfterLoad = false
        pausedByAudioFocus = false
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        stopListeningTicker()
        unregisterNoisyReceiver()
        abandonAudioFocus()
        runCatching { tts?.stop() }
        currentBook = null
        currentSentences = emptyList()
        currentSentenceIndex = 0
        queuedUpToIndex = -1
        _state.value = _state.value.copy(
            active = false,
            isPlaying = false,
            hasStartedPlayback = false,
            isLoading = false,
            book = null,
            chapterTitle = "",
            sentences = emptyList(),
            sentenceIndex = 0,
            activeStartCharOffset = -1,
            activeEndCharOffset = -1,
            sleepTimerMinutes = null,
            sleepTimerRemainingSec = null,
            sleepAtChapterEnd = false,
            errorMessage = null,
        )
        if (!isRobolectric) {
            AudiobookPlaybackService.stop(appContext)
        }
    }

    fun release() {
        stop()
        if (AudiobookPlaybackService.actionBridge != null) {
            AudiobookPlaybackService.actionBridge = null
        }
        scope.cancel()
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        ttsInitializing = false
    }

    private fun startListeningTicker() {
        if (listeningTickJob?.isActive == true) return
        listeningTickJob = scope.launch {
            var accSec = 0
            var sliceStartMs = System.currentTimeMillis()
            try {
                while (_state.value.active && _state.value.isPlaying) {
                    delay(1000L)
                    if (!_state.value.isPlaying) break
                    if (accSec == 0) sliceStartMs = System.currentTimeMillis() - 1000L
                    accSec++
                    if (accSec >= 10) {
                        val bookId = currentBook?.id
                        val nowMs = System.currentTimeMillis()
                        if (!bookId.isNullOrBlank()) {
                            onRecordListeningSlice(bookId, sliceStartMs, nowMs, accSec)
                        }
                        accSec = 0
                        sliceStartMs = nowMs
                    }
                }
            } finally {
                if (accSec > 0) {
                    val bookId = currentBook?.id
                    if (!bookId.isNullOrBlank()) {
                        onRecordListeningSlice(bookId, sliceStartMs, System.currentTimeMillis(), accSec)
                    }
                }
            }
        }
    }

    private fun stopListeningTicker() {
        listeningTickJob?.cancel()
        listeningTickJob = null
    }

    private fun ensureTtsInitialized() {
        if (ttsReady || ttsInitializing || isRobolectric) return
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
                            restartPipelineFrom(currentSentenceIndex)
                        }
                    } else {
                        ttsReady = false
                        pendingStartAfterInit = false
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            errorMessage = "系统语音引擎初始化失败，请检查系统 TTS 设置",
                        )
                        stopListeningTicker()
                        syncServiceState()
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
            )?.take(36)?.map { v ->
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
                        if (token != sessionToken.get() || !_state.value.isPlaying) return@launch
                        val span = currentSentences.getOrNull(sIdx) ?: return@launch
                        currentSentenceIndex = sIdx
                        _state.value = _state.value.copy(
                            chapterIndex = chIdx,
                            sentenceIndex = sIdx,
                            activeStartCharOffset = span.startOffset,
                            activeEndCharOffset = span.endOffset,
                        )
                        // Zero-gap lookahead: top up the next 2 sentences via QUEUE_ADD
                        topUpQueueLookahead(token, chIdx)
                    }
                }

                override fun onDone(utteranceId: String?) {
                    val (token, chIdx, sIdx) = parseUtteranceId(utteranceId) ?: return
                    scope.launch {
                        if (token != sessionToken.get() || !_state.value.isPlaying) return@launch
                        if (sIdx >= currentSentences.lastIndex) {
                            handleChapterCompleted(chIdx)
                        } else {
                            // Safety fallback if lookahead queue was truncated by engine
                            topUpQueueLookahead(token, chIdx)
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    val (token, _, sIdx) = parseUtteranceId(utteranceId) ?: return
                    scope.launch {
                        if (token != sessionToken.get() || !_state.value.isPlaying) return@launch
                        val nextIdx = sIdx + 1
                        if (nextIdx in currentSentences.indices) {
                            restartPipelineFrom(nextIdx)
                        } else {
                            handleChapterCompleted(currentChapterIndex)
                        }
                    }
                }
            },
        )
    }

    private fun handleChapterCompleted(finishedChapterIndex: Int) {
        if (_state.value.sleepAtChapterEnd) {
            pauseInternal()
            _state.value = _state.value.copy(sleepAtChapterEnd = false)
            return
        }
        val book = currentBook
        if (book != null && _state.value.autoAdvanceChapter && finishedChapterIndex + 1 < book.chapters.size) {
            loadAndStartChapter(book, finishedChapterIndex + 1, startAtEnd = false, autoPlay = true)
        } else {
            pauseInternal()
        }
    }

    private fun applySelectedVoice(voiceName: String?) {
        val engine = tts ?: return
        if (voiceName.isNullOrBlank()) return
        runCatching {
            val match = engine.voices?.firstOrNull { it.name == voiceName }
            if (match != null) {
                engine.voice = match
            }
        }
    }

    /**
     * Flushes TTS queue and seeds [startIndex] + up to 2 lookahead sentences via `QUEUE_ADD`
     * so sentence transitions have zero inter-utterance dead air.
     */
    private fun restartPipelineFrom(startIndex: Int) {
        val engine = tts ?: return
        if (!ttsReady || currentSentences.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, currentSentences.lastIndex)
        currentSentenceIndex = safeIdx
        if (!requestAudioFocus()) {
            _state.value = _state.value.copy(isPlaying = false)
            stopListeningTicker()
            syncServiceState()
            return
        }
        registerNoisyReceiver()
        val token = sessionToken.incrementAndGet()
        queuedUpToIndex = safeIdx - 1

        val span = currentSentences[safeIdx]
        _state.value = _state.value.copy(
            isPlaying = true,
            sentenceIndex = safeIdx,
            activeStartCharOffset = span.startOffset,
            activeEndCharOffset = span.endOffset,
        )

        runCatching { engine.setSpeechRate(_state.value.speechRate) }
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        val firstUid = buildUtteranceId(token, currentChapterIndex, safeIdx)
        runCatching {
            engine.speak(span.text, TextToSpeech.QUEUE_FLUSH, params, firstUid)
        }
        queuedUpToIndex = safeIdx
        topUpQueueLookahead(token, currentChapterIndex)
        startListeningTicker()
        syncServiceState()
    }

    private fun topUpQueueLookahead(token: Int, chIdx: Int) {
        val engine = tts ?: return
        if (!ttsReady || token != sessionToken.get() || !_state.value.isPlaying) return
        val targetEnd = (currentSentenceIndex + LOOKAHEAD_SENTENCES).coerceAtMost(currentSentences.lastIndex)
        if (queuedUpToIndex >= targetEnd) return
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        for (idx in (queuedUpToIndex + 1)..targetEnd) {
            val span = currentSentences.getOrNull(idx) ?: break
            val uid = buildUtteranceId(token, chIdx, idx)
            runCatching {
                engine.speak(span.text, TextToSpeech.QUEUE_ADD, params, uid)
            }
            queuedUpToIndex = idx
        }
    }

    private fun resumeCurrentSentence() {
        if (currentSentences.isEmpty()) return
        _state.value = _state.value.copy(
            isPlaying = true,
            hasStartedPlayback = true,
        )
        ensureTtsInitialized()
        if (ttsReady) {
            restartPipelineFrom(currentSentenceIndex)
        } else {
            pendingStartAfterInit = true
            startListeningTicker()
            syncServiceState()
        }
    }

    private fun pauseInternal() {
        sessionToken.incrementAndGet()
        pendingStartAfterInit = false
        queuedUpToIndex = -1
        runCatching { tts?.stop() }
        stopListeningTicker()
        unregisterNoisyReceiver()
        abandonAudioFocus()
        _state.value = _state.value.copy(isPlaying = false)
        if (_state.value.active) {
            syncServiceState()
        }
    }

    private fun syncServiceState() {
        if (isRobolectric) return
        val cur = _state.value
        val book = cur.book
        if (!cur.active || book == null || (!cur.isPlaying && !cur.hasStartedPlayback)) {
            AudiobookPlaybackService.stop(appContext)
            return
        }
        AudiobookPlaybackService.sync(
            context = appContext,
            bookTitle = cleanBookTitle(book.title),
            chapterTitle = cur.chapterTitle,
            coverPath = book.coverPath,
            isPlaying = cur.isPlaying,
            speechRate = cur.speechRate,
        )
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(audioFocusListener)
                    .build()
                focusRequest = req
                am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN,
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        }.getOrDefault(true)
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusListener)
            }
        }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered || isRobolectric) return
        runCatching {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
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
        private const val LOOKAHEAD_SENTENCES = 2

        private fun buildUtteranceId(token: Int, chIdx: Int, sIdx: Int): String =
            "ab:$token:$chIdx:$sIdx"

        private fun parseUtteranceId(uid: String?): Triple<Int, Int, Int>? {
            if (uid.isNullOrBlank() || !uid.startsWith("ab:")) return null
            val parts = uid.split(':')
            if (parts.size != 4) return null
            val token = parts[1].toIntOrNull() ?: return null
            val ch = parts[2].toIntOrNull() ?: return null
            val s = parts[3].toIntOrNull() ?: return null
            return Triple(token, ch, s)
        }
    }
}
