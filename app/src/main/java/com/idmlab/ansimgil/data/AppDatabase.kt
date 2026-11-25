package com.idmlab.ansimgil.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 로컬 Room DB. 스키마를 바꾸면 version을 올리고 Migration을 추가한다.
 * 오류를 이유로 사용자 DB를 조용히 초기화하지 않는다(fallbackToDestructiveMigration 사용 금지).
 */
@Database(
    entities = [
        CautionZoneEntity::class,
        FavoritePlaceEntity::class,
        TripRecordEntity::class,
        VoiceClipEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun zoneDao(): CautionZoneDao
    abstract fun favoriteDao(): FavoritePlaceDao
    abstract fun tripDao(): TripRecordDao
    abstract fun voiceClipDao(): VoiceClipDao

    companion object {
        const val NAME = "ansimgil.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME).build()
    }
}
