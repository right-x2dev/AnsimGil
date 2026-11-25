package com.idmlab.ansimgil.data

import com.idmlab.ansimgil.domain.PhraseId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.UUID

data class VoiceClip(
    val phraseId: PhraseId,
    val fileName: String,
    val durationMs: Long,
    val enabled: Boolean,
    val fileExists: Boolean,
) {
    /** 파일이 있고 적용된 녹음만 안내에 쓴다. */
    val usable: Boolean get() = enabled && fileExists
}

/**
 * 가족 음성 녹음 파일 관리. 앱 내부 저장소(filesDir/voice)만 사용하며 외부로 업로드하지 않는다.
 * DB에는 상대 파일 이름만 저장하고, 읽을 때마다 파일 존재 여부를 확인한다.
 */
class VoiceRepository(
    private val dao: VoiceClipDao,
    private val voiceDir: File,
    private val io: CoroutineDispatcher,
) {
    val clips: Flow<Map<PhraseId, VoiceClip>> = dao.observeAll().map { list ->
        list.mapNotNull { it.toClip() }.associateBy { it.phraseId }
    }

    private fun VoiceClipEntity.toClip(): VoiceClip? {
        val phrase = PhraseId.entries.firstOrNull { it.name == phraseId } ?: return null
        return VoiceClip(phrase, fileName, durationMs, enabled, File(voiceDir, fileName).isFile)
    }

    /** 녹음용 임시 파일. 녹음이 성공했을 때만 [commitRecording]으로 확정한다. */
    fun newTempFile(phraseId: PhraseId): File {
        voiceDir.mkdirs()
        return File(voiceDir, "${phraseId.name}.recording.m4a")
    }

    suspend fun commitRecording(phraseId: PhraseId, temp: File, durationMs: Long, now: Instant): SaveResult =
        withContext(io) {
            try {
                if (!temp.isFile || temp.length() == 0L) {
                    temp.delete()
                    return@withContext SaveResult.Failed("녹음이 저장되지 않았어요. 다시 녹음해 주세요")
                }
                val finalName = "${phraseId.name}_${UUID.randomUUID()}.m4a"
                val target = File(voiceDir, finalName)
                if (!temp.renameTo(target)) {
                    temp.delete()
                    return@withContext SaveResult.Failed("녹음 파일을 저장하지 못했어요")
                }
                val old = dao.get(phraseId.name)
                dao.upsert(VoiceClipEntity(phraseId.name, finalName, durationMs, true, now.toEpochMilli()))
                if (old != null && old.fileName != finalName) File(voiceDir, old.fileName).delete()
                SaveResult.Saved
            } catch (e: Exception) {
                SaveResult.Failed("녹음 파일을 저장하지 못했어요")
            }
        }

    suspend fun discardTemp(temp: File) = withContext(io) { temp.delete() }

    suspend fun setEnabled(phraseId: PhraseId, enabled: Boolean) = withContext(io) {
        val current = dao.get(phraseId.name) ?: return@withContext
        dao.upsert(current.copy(enabled = enabled))
    }

    /** 파일과 참조를 함께 지운다. */
    suspend fun delete(phraseId: PhraseId) = withContext(io) {
        val current = dao.get(phraseId.name)
        if (current != null) File(voiceDir, current.fileName).delete()
        dao.delete(phraseId.name)
    }

    suspend fun deleteAll() = withContext(io) {
        dao.deleteAll()
        voiceDir.listFiles()?.forEach { it.delete() }
    }

    /** 안내 재생용: 쓸 수 있는 녹음 파일. 없으면 null(기본 음성으로 대체). */
    suspend fun usableFile(phraseId: PhraseId): File? = withContext(io) {
        val e = dao.get(phraseId.name) ?: return@withContext null
        if (!e.enabled) return@withContext null
        File(voiceDir, e.fileName).takeIf { it.isFile && it.length() > 0 }
    }

    /** 미리듣기용: 적용 여부와 관계없이 파일이 있으면 돌려준다. */
    suspend fun anyFile(phraseId: PhraseId): File? = withContext(io) {
        val e = dao.get(phraseId.name) ?: return@withContext null
        File(voiceDir, e.fileName).takeIf { it.isFile && it.length() > 0 }
    }
}
