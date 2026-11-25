package com.idmlab.ansimgil.data

import com.idmlab.ansimgil.domain.CautionZone
import com.idmlab.ansimgil.domain.DiagramPoint
import com.idmlab.ansimgil.domain.FavoritePlace
import com.idmlab.ansimgil.domain.TripRecord
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

/** 저장 결과. 저장이 확인된 경우에만 성공 메시지를 보여준다. */
sealed interface SaveResult {
    data object Saved : SaveResult
    data class Failed(val message: String) : SaveResult
}

class ZoneRepository(
    private val dao: CautionZoneDao,
    private val io: CoroutineDispatcher,
) {
    val zones: Flow<List<CautionZone>> = dao.observeAll().map { list -> list.mapNotNull { it.toDomain() } }

    suspend fun get(id: String): CautionZone? = withContext(io) { dao.get(id)?.toDomain() }

    suspend fun save(zone: CautionZone): SaveResult = withContext(io) {
        try {
            dao.upsert(zone.toEntity())
            if (dao.get(zone.id) != null) SaveResult.Saved else SaveResult.Failed("저장을 확인하지 못했어요")
        } catch (e: Exception) {
            SaveResult.Failed("저장하지 못했어요. 다시 시도해 주세요")
        }
    }

    suspend fun delete(id: String): Boolean = withContext(io) {
        try {
            dao.delete(id) > 0
        } catch (e: Exception) {
            false
        }
    }

    suspend fun deleteDemoZones(): Int = withContext(io) { dao.deleteDiagramZones() }

    fun newId(): String = UUID.randomUUID().toString()
}

class FavoriteRepository(
    private val dao: FavoritePlaceDao,
    private val io: CoroutineDispatcher,
) {
    val favorites: Flow<List<FavoritePlace>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun add(name: String, targetPlaceId: String, now: Instant): SaveResult = withContext(io) {
        try {
            dao.upsert(FavoritePlaceEntity(UUID.randomUUID().toString(), name.trim(), targetPlaceId, now.toEpochMilli()))
            SaveResult.Saved
        } catch (e: Exception) {
            SaveResult.Failed("저장하지 못했어요. 다시 시도해 주세요")
        }
    }

    suspend fun delete(id: String) = withContext(io) { dao.delete(id) }

    suspend fun deleteAll() = withContext(io) { dao.deleteAll() }
}

class TripRepository(
    private val dao: TripRecordDao,
    private val io: CoroutineDispatcher,
) {
    val trips: Flow<List<TripRecord>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    /** 같은 주행(id)은 한 번만 저장한다. 이미 있으면 false. */
    suspend fun saveOnce(record: TripRecord, routePoints: List<DiagramPoint>): Boolean = withContext(io) {
        try {
            if (dao.count(record.id) > 0) return@withContext false
            dao.upsert(record.toEntity(routePoints))
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun get(id: String): TripRecord? = withContext(io) { dao.get(id)?.toDomain() }

    suspend fun deleteSimulationTrips(): Int = withContext(io) { dao.deleteSimulationTrips() }
}
