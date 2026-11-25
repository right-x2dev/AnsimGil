package com.idmlab.ansimgil.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 로컬 Room DB. 스키마를 바꾸면 version을 올리고 Migration을 추가한다.
 * 오류를 이유로 사용자 DB를 조용히 초기화하지 않는다(fallbackToDestructiveMigration 사용 금지).
 * 버전 1은 첫 APK 설치 시점에 확정된다. 그 이후 스키마 변경부터 Migration을 쓴다.
 */
@Database(
    entities = [
        CautionZoneEntity::class,
        FavoritePlaceEntity::class,
        TripRecordEntity::class,
        VoiceClipEntity::class,
        ConditionCheckEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun zoneDao(): CautionZoneDao
    abstract fun favoriteDao(): FavoritePlaceDao
    abstract fun tripDao(): TripRecordDao
    abstract fun voiceClipDao(): VoiceClipDao
    abstract fun conditionDao(): ConditionCheckDao

    companion object {
        const val NAME = "ansimgil.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME).build()
    }
}
