package com.idmlab.ansimgil.data

import com.idmlab.ansimgil.domain.ConditionAnswers
import com.idmlab.ansimgil.domain.ConditionQuestion
import com.idmlab.ansimgil.domain.DataOrigin
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

data class ConditionRecord(val id: String, val createdAt: Instant, val answers: ConditionAnswers)

class ConditionRepository(
    private val dao: ConditionCheckDao,
    private val io: CoroutineDispatcher,
) {
    val recent: Flow<List<ConditionRecord>> = dao.observeRecent(10).map { list ->
        list.map { e ->
            ConditionRecord(
                id = e.id,
                createdAt = Instant.ofEpochMilli(e.createdAt),
                answers = ConditionAnswers(
                    mapOf(
                        ConditionQuestion.SLEEP to e.sleep,
                        ConditionQuestion.BODY to e.body,
                        ConditionQuestion.DIZZY to e.dizzy,
                    ),
                    e.skipped,
                ),
            )
        }
    }

    suspend fun save(answers: ConditionAnswers, now: Instant): SaveResult = withContext(io) {
        try {
            val id = UUID.randomUUID().toString()
            dao.upsert(
                ConditionCheckEntity(
                    id = id,
                    createdAt = now.toEpochMilli(),
                    sleep = answers.answers[ConditionQuestion.SLEEP],
                    body = answers.answers[ConditionQuestion.BODY],
                    dizzy = answers.answers[ConditionQuestion.DIZZY],
                    skipped = answers.skipped,
                    origin = DataOrigin.SELF_REPORTED.name,
                ),
            )
            if (dao.count(id) == 1) SaveResult.Saved else SaveResult.Failed("저장을 확인하지 못했어요")
        } catch (e: Exception) {
            SaveResult.Failed("저장하지 못했어요. 다시 시도해 주세요")
        }
    }
}
