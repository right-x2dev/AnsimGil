package com.idmlab.ansimgil.service.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.idmlab.ansimgil.R
import com.idmlab.ansimgil.data.VoiceRepository
import com.idmlab.ansimgil.domain.PhraseId
import com.idmlab.ansimgil.domain.VoiceChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/** 실제로 재생한 음원. 화면 표시와 시험 기록에 쓴다. */
enum class VoiceSource(val label: String) {
    FAMILY("가족 녹음"),
    TTS("기본 음성(기기 음성)"),
    BUNDLED("기본 음성(앱 내장)"),
}

data class VoiceRequest(
    val key: String,
    val phraseId: PhraseId,
    val choice: VoiceChoice,
    /** 큰 값이 우선. 주의 구간 안내가 일반 안내보다 우선한다. */
    val priority: Int,
    val ttlMillis: Long = 6_000,
    val createdAt: Long = SystemClock.elapsedRealtime(),
    /** 재생 직전에 다시 확인하는 유효성(예: 주행이 아직 진행 중인지). */
    val stillValid: () -> Boolean = { true },
)

data class SpeakingInfo(val key: String, val phraseId: PhraseId, val source: VoiceSource)

interface GuidanceVoice {
    fun play(request: VoiceRequest)
    fun stopAll()
}

/**
 * 한 번에 하나의 발화만 재생한다. 대기 안내는 최신 1개만 두고, 유효 시간이 지난 안내는 버린다.
 * 가족 녹음 → (실패 시) 기본 음성. 기본 음성은 기기 한국어 TTS가 준비됐을 때만 쓰고, 아니면 앱 내장 음원.
 */
class AudioService(
    context: Context,
    private val voiceRepository: VoiceRepository,
    private val mainScope: CoroutineScope,
) : GuidanceVoice {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener({ change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                stopAll()
            }
        }, mainHandler)
        .build()

    private var tts: TextToSpeech? = null
    private val _ttsKoreanReady = MutableStateFlow(false)
    val ttsKoreanReady: StateFlow<Boolean> = _ttsKoreanReady.asStateFlow()

    private val _speaking = MutableStateFlow<SpeakingInfo?>(null)
    val speaking: StateFlow<SpeakingInfo?> = _speaking.asStateFlow()

    private var player: MediaPlayer? = null
    private var current: VoiceRequest? = null
    private var pending: VoiceRequest? = null
    private var generation = 0

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) stopAll()
        }
    }

    private var receiverRegistered = false

    init {
        ensureReady()
    }

    /** 화면이 다시 만들어질 때 호출. shutdown 이후라면 TTS와 수신기를 다시 준비한다. */
    fun ensureReady() {
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                appContext,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverRegistered = true
        }
        if (tts == null) initTts()
    }

    private fun initTts() {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(appContext) { status ->
            mainHandler.post {
                val e = engine ?: return@post
                if (status != TextToSpeech.SUCCESS) {
                    _ttsKoreanReady.value = false
                    return@post
                }
                val result = try {
                    e.setLanguage(Locale.KOREAN)
                } catch (ex: Exception) {
                    TextToSpeech.LANG_NOT_SUPPORTED
                }
                val needsNetwork = try {
                    e.voice?.isNetworkConnectionRequired == true
                } catch (ex: Exception) {
                    true
                }
                e.setAudioAttributes(attributes)
                e.setOnUtteranceProgressListener(ttsListener)
                _ttsKoreanReady.value = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED && !needsNetwork
            }
        }
        tts = engine
    }

    private val ttsListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            mainHandler.post { if (utteranceId == currentUtteranceId()) finishCurrent() }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            mainHandler.post { if (utteranceId == currentUtteranceId()) fallbackToBundled() }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            mainHandler.post { if (utteranceId == currentUtteranceId()) fallbackToBundled() }
        }
    }

    private fun currentUtteranceId(): String? = current?.let { "${it.key}#$generation" }

    override fun play(request: VoiceRequest) {
        mainHandler.post { handle(request) }
    }

    /** 음성 관리 화면의 미리듣기. 진행 중인 안내를 멈추고 바로 재생한다. */
    fun preview(phraseId: PhraseId, choice: VoiceChoice, file: File? = null) {
        mainHandler.post {
            stopInternal(clearPending = true)
            val req = VoiceRequest("preview-${phraseId.name}-${choice.name}", phraseId, choice, priority = 100)
            if (file != null) startWithFile(req, file) else start(req)
        }
    }

    private fun handle(request: VoiceRequest) {
        val cur = current
        if (cur == null) {
            start(request)
        } else if (request.priority > cur.priority) {
            stopInternal(clearPending = false)
            start(request)
        } else {
            pending = request
        }
    }

    private fun start(req: VoiceRequest) {
        current = req
        generation++
        if (!requestFocus()) {
            current = null
            _speaking.value = null
            return
        }
        if (req.choice == VoiceChoice.FAMILY) {
            val gen = generation
            mainScope.launch {
                val file = voiceRepository.usableFile(req.phraseId)
                if (gen != generation || current !== req) return@launch
                if (file != null && playFile(req, file)) return@launch
                playDefault(req)
            }
        } else {
            playDefault(req)
        }
    }

    private fun startWithFile(req: VoiceRequest, file: File) {
        current = req
        generation++
        if (!requestFocus()) {
            current = null
            return
        }
        if (!playFile(req, file)) playDefault(req)
    }

    private fun playDefault(req: VoiceRequest) {
        val engine = tts
        if (_ttsKoreanReady.value && engine != null) {
            _speaking.value = SpeakingInfo(req.key, req.phraseId, VoiceSource.TTS)
            val r = engine.speak(req.phraseId.text, TextToSpeech.QUEUE_FLUSH, null, "${req.key}#$generation")
            if (r == TextToSpeech.SUCCESS) return
        }
        playBundled(req)
    }

    private fun fallbackToBundled() {
        val req = current ?: return
        playBundled(req)
    }

    private fun playFile(req: VoiceRequest, file: File): Boolean {
        releasePlayer()
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(attributes)
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            attachAndStart(mp, req, VoiceSource.FAMILY, onError = { playDefault(req) })
            true
        } catch (e: Exception) {
            mp.release()
            false
        }
    }

    private fun playBundled(req: VoiceRequest) {
        releasePlayer()
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(attributes)
            appContext.resources.openRawResourceFd(rawResFor(req.phraseId)).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.prepare()
            attachAndStart(mp, req, VoiceSource.BUNDLED, onError = { finishCurrent() })
        } catch (e: Exception) {
            mp.release()
            finishCurrent()
        }
    }

    private fun attachAndStart(mp: MediaPlayer, req: VoiceRequest, source: VoiceSource, onError: () -> Unit) {
        val gen = generation
        mp.setOnCompletionListener {
            if (gen == generation) finishCurrent()
        }
        mp.setOnErrorListener { _, _, _ ->
            if (gen == generation) {
                releasePlayer()
                onError()
            }
            true
        }
        player = mp
        _speaking.value = SpeakingInfo(req.key, req.phraseId, source)
        mp.start()
    }

    private fun finishCurrent() {
        releasePlayer()
        current = null
        _speaking.value = null
        val next = pending
        pending = null
        if (next != null && isFresh(next)) {
            start(next)
        } else {
            abandonFocus()
        }
    }

    private fun isFresh(req: VoiceRequest): Boolean =
        SystemClock.elapsedRealtime() - req.createdAt <= req.ttlMillis && req.stillValid()

    override fun stopAll() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            stopInternal(clearPending = true)
            abandonFocus()
        } else {
            mainHandler.post {
                stopInternal(clearPending = true)
                abandonFocus()
            }
        }
    }

    private fun stopInternal(clearPending: Boolean) {
        generation++
        if (clearPending) pending = null
        releasePlayer()
        tts?.stop()
        current = null
        _speaking.value = null
    }

    private fun releasePlayer() {
        val mp = player ?: return
        player = null
        try {
            mp.setOnCompletionListener(null)
            mp.setOnErrorListener(null)
            if (mp.isPlaying) mp.stop()
        } catch (e: IllegalStateException) {
            // 이미 끝난 플레이어. 아래에서 release만 한다.
        } finally {
            mp.release()
        }
    }

    private fun requestFocus(): Boolean =
        audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    private fun abandonFocus() {
        audioManager.abandonAudioFocusRequest(focusRequest)
    }

    fun shutdown() {
        stopInternal(clearPending = true)
        abandonFocus()
        tts?.shutdown()
        tts = null
        _ttsKoreanReady.value = false
        if (receiverRegistered) {
            try {
                appContext.unregisterReceiver(noisyReceiver)
            } catch (e: IllegalArgumentException) {
                // 이미 해제됨
            }
            receiverRegistered = false
        }
    }

    companion object {
        const val PRIORITY_GENERAL = 1
        const val PRIORITY_CAUTION = 10

        fun rawResFor(phraseId: PhraseId): Int = when (phraseId) {
            PhraseId.CAUTION_NOTICE_1KM -> R.raw.phrase_caution_notice_1km
            PhraseId.CAUTION_NEAR_INTERSECTION -> R.raw.phrase_caution_near_intersection
            PhraseId.CAUTION_NEAR_GENERAL -> R.raw.phrase_caution_near_general
            PhraseId.CLOSE_NARROW_VIEW -> R.raw.phrase_close_narrow_view
            PhraseId.CLOSE_LANE_CHANGE -> R.raw.phrase_close_lane_change
            PhraseId.CLOSE_LEFT_TURN -> R.raw.phrase_close_left_turn
            PhraseId.CLOSE_PARKING -> R.raw.phrase_close_parking
            PhraseId.CLOSE_CUSTOM -> R.raw.phrase_close_custom
            PhraseId.TRIP_START -> R.raw.phrase_trip_start
            PhraseId.ARRIVED -> R.raw.phrase_arrived
            PhraseId.REST_REMINDER -> R.raw.phrase_rest_reminder
        }
    }
}
