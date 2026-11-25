package com.idmlab.ansimgil.service.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import java.io.File

/**
 * 문구 녹음기. 최대 15초. RECORD_AUDIO 권한이 있을 때만 호출한다.
 * 사용 후 반드시 stop 또는 cancel로 release한다.
 */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var startedAt: Long = 0L
    @Volatile private var maxReached = false

    val isRecording: Boolean get() = recorder != null

    /** 성공하면 true. 실패하면 자원을 정리하고 false. */
    fun start(target: File, onMaxDuration: () -> Unit): Boolean {
        release()
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) return false
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(96_000)
            r.setMaxDuration(MAX_DURATION_MS)
            r.setOutputFile(target.absolutePath)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    maxReached = true
                    onMaxDuration()
                }
            }
            maxReached = false
            r.prepare()
            r.start()
            recorder = r
            startedAt = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) {
            r.release()
            recorder = null
            false
        }
    }

    /** 녹음을 끝내고 길이(ms)를 돌려준다. 너무 짧거나 실패하면 null. */
    fun stop(): Long? {
        val r = recorder ?: return null
        val duration = SystemClock.elapsedRealtime() - startedAt
        val ok = try {
            r.stop()
            true
        } catch (e: RuntimeException) {
            // 최대 길이에 도달하면 녹음기가 스스로 멈춰 stop이 실패할 수 있다. 이때 파일은 완성되어 있다.
            maxReached
        } finally {
            r.release()
            recorder = null
        }
        return if (ok && duration >= MIN_DURATION_MS) duration.coerceAtMost(MAX_DURATION_MS.toLong()) else null
    }

    fun release() {
        val r = recorder ?: return
        try {
            r.stop()
        } catch (e: RuntimeException) {
            // 녹음이 시작 직후 중단되면 stop이 실패할 수 있다. 파일은 호출 쪽에서 버린다.
        } finally {
            r.release()
            recorder = null
        }
    }

    companion object {
        const val MAX_DURATION_MS = 15_000
        const val MIN_DURATION_MS = 500L
    }
}
