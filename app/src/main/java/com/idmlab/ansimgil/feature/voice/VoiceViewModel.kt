package com.idmlab.ansimgil.feature.voice

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.idmlab.ansimgil.app.AppContainer
import com.idmlab.ansimgil.data.SaveResult
import com.idmlab.ansimgil.data.VoiceClip
import com.idmlab.ansimgil.domain.PhraseId
import com.idmlab.ansimgil.domain.VoiceChoice
import com.idmlab.ansimgil.service.audio.VoiceRecorder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class RecordingState(val phraseId: PhraseId, val elapsedMs: Long)

class VoiceViewModel(
    private val container: AppContainer,
    app: Application,
) : ViewModel() {

    private val recorder = VoiceRecorder(app)
    private var tempFile: File? = null
    private var timerJob: Job? = null
    private var recordStart = 0L

    val clips: StateFlow<Map<PhraseId, VoiceClip>> =
        container.voiceRepository.clips.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _recording = MutableStateFlow<RecordingState?>(null)
    val recording: StateFlow<RecordingState?> = _recording.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun startRecording(phraseId: PhraseId) {
        if (_recording.value != null) return
        container.audioService.stopAll()
        val temp = container.voiceRepository.newTempFile(phraseId)
        val ok = recorder.start(temp) {
            viewModelScope.launch { stopRecording() }
        }
        if (!ok) {
            temp.delete()
            _message.value = "녹음을 시작하지 못했어요. 다른 앱이 마이크를 쓰고 있는지 확인해 주세요"
            return
        }
        tempFile = temp
        recordStart = SystemClock.elapsedRealtime()
        _recording.value = RecordingState(phraseId, 0)
        _message.value = null
        timerJob = viewModelScope.launch {
            while (_recording.value != null) {
                delay(200)
                val cur = _recording.value ?: break
                _recording.value = cur.copy(elapsedMs = SystemClock.elapsedRealtime() - recordStart)
            }
        }
    }

    fun stopRecording() {
        val state = _recording.value ?: return
        val temp = tempFile ?: return
        timerJob?.cancel()
        _recording.value = null
        tempFile = null
        val duration = recorder.stop()
        viewModelScope.launch {
            if (duration == null) {
                container.voiceRepository.discardTemp(temp)
                _message.value = "녹음이 너무 짧거나 저장되지 않았어요. 다시 녹음해 주세요"
                return@launch
            }
            when (val r = container.voiceRepository.commitRecording(state.phraseId, temp, duration, container.clock.now())) {
                SaveResult.Saved -> _message.value = "녹음을 저장했어요. 이 문구에 가족 음성을 사용해요"
                is SaveResult.Failed -> _message.value = r.message
            }
        }
    }

    fun playFamily(phraseId: PhraseId) {
        viewModelScope.launch {
            val f = container.voiceRepository.anyFile(phraseId)
            if (f == null) {
                _message.value = "녹음 파일이 없어요. 다시 녹음해 주세요"
            } else {
                container.audioService.preview(phraseId, VoiceChoice.FAMILY, f)
            }
        }
    }

    fun playDefault(phraseId: PhraseId) {
        container.audioService.preview(phraseId, VoiceChoice.DEFAULT)
    }

    fun setEnabled(phraseId: PhraseId, enabled: Boolean) {
        viewModelScope.launch { container.voiceRepository.setEnabled(phraseId, enabled) }
    }

    /** 재생과 대기 안내를 멈추고 파일·참조를 지운다. 해당 안내는 기본 음성으로 돌아간다. */
    fun delete(phraseId: PhraseId) {
        container.audioService.stopAll()
        viewModelScope.launch {
            container.voiceRepository.delete(phraseId)
            _message.value = "녹음을 지웠어요. 이 문구는 기본 음성으로 안내해요"
        }
    }

    fun giveConsent(name: String) {
        viewModelScope.launch { container.settingsRepository.setVoiceConsent(name, container.clock.now()) }
    }

    fun withdrawConsent() {
        cancelRecording()
        container.audioService.stopAll()
        viewModelScope.launch {
            container.voiceRepository.deleteAll()
            container.settingsRepository.clearVoiceConsent()
            _message.value = "동의를 철회하고 녹음을 모두 지웠어요"
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun cancelRecording() {
        timerJob?.cancel()
        recorder.release()
        tempFile?.delete()
        tempFile = null
        _recording.value = null
    }

    override fun onCleared() {
        cancelRecording()
        super.onCleared()
    }
}
