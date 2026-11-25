package com.idmlab.ansimgil.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CautionZoneDao {
    @Query("SELECT * FROM caution_zones ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<CautionZoneEntity>>

    @Query("SELECT * FROM caution_zones WHERE id = :id")
    suspend fun get(id: String): CautionZoneEntity?

    @Upsert
    suspend fun upsert(entity: CautionZoneEntity)

    @Query("DELETE FROM caution_zones WHERE id = :id")
    suspend fun delete(id: String): Int

    @Query("DELETE FROM caution_zones WHERE coordType = 'DIAGRAM'")
    suspend fun deleteDiagramZones(): Int
}

@Dao
interface FavoritePlaceDao {
    @Query("SELECT * FROM favorite_places ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<FavoritePlaceEntity>>

    @Upsert
    suspend fun upsert(entity: FavoritePlaceEntity)

    @Query("DELETE FROM favorite_places WHERE id = :id")
    suspend fun delete(id: String): Int

    @Query("DELETE FROM favorite_places")
    suspend fun deleteAll(): Int
}

@Dao
interface TripRecordDao {
    @Query("SELECT * FROM trip_records ORDER BY endedAt DESC")
    fun observeAll(): Flow<List<TripRecordEntity>>

    @Query("SELECT * FROM trip_records WHERE id = :id")
    suspend fun get(id: String): TripRecordEntity?

    @Upsert
    suspend fun upsert(entity: TripRecordEntity)

    @Query("SELECT COUNT(*) FROM trip_records WHERE id = :id")
    suspend fun count(id: String): Int

    @Query("DELETE FROM trip_records WHERE origin = 'SIMULATION'")
    suspend fun deleteSimulationTrips(): Int
}

@Dao
interface VoiceClipDao {
    @Query("SELECT * FROM voice_clips")
    fun observeAll(): Flow<List<VoiceClipEntity>>

    @Query("SELECT * FROM voice_clips")
    suspend fun getAll(): List<VoiceClipEntity>

    @Query("SELECT * FROM voice_clips WHERE phraseId = :phraseId")
    suspend fun get(phraseId: String): VoiceClipEntity?

    @Upsert
    suspend fun upsert(entity: VoiceClipEntity)

    @Query("DELETE FROM voice_clips WHERE phraseId = :phraseId")
    suspend fun delete(phraseId: String): Int

    @Query("DELETE FROM voice_clips")
    suspend fun deleteAll(): Int
}

@Dao
interface ConditionCheckDao {
    @Query("SELECT * FROM condition_checks ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ConditionCheckEntity>>

    @Upsert
    suspend fun upsert(entity: ConditionCheckEntity)

    @Query("SELECT COUNT(*) FROM condition_checks WHERE id = :id")
    suspend fun count(id: String): Int
}
