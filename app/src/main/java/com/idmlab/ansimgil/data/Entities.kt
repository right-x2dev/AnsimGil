package com.idmlab.ansimgil.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/*
 * 직렬화 규칙
 * - UUID·열거형: 문자열(name)
 * - 시각: epoch milli(Long, UTC). 화면 표시 때 Asia/Seoul로 변환
 * - 좌표: coordType(DIAGRAM|GEO)에 따라 x·y 또는 위도·경도 열만 사용
 * - 이름 목록: 단위 구분자(\u001F)로 연결
 */

@Entity(tableName = "caution_zones")
data class CautionZoneEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coordType: String,
    val x: Double?,
    val y: Double?,
    val latitude: Double?,
    val longitude: Double?,
    val radiusMeters: Double,
    val reason: String,
    val customReason: String?,
    val memo: String,
    val avoidEnabled: Boolean,
    val guidanceEnabled: Boolean,
    val voiceChoice: String,
    val origin: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "favorite_places")
data class FavoritePlaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetPlaceId: String,
    val createdAt: Long,
)

@Entity(tableName = "trip_records")
data class TripRecordEntity(
    @PrimaryKey val id: String,
    val routeKind: String,
    val routeId: String,
    val destinationName: String,
    val distanceMeters: Double,
    val scenarioSeconds: Long,
    val startedAt: Long,
    val endedAt: Long,
    val status: String,
    val origin: String,
    val avoidedZoneNames: String,
    val passedZoneNames: String,
    val cueCount: Int,
    /** 주행 당시 경로 점 목록 스냅샷("x,y;x,y"). 구간을 나중에 지워도 바뀌지 않는다. */
    val routeSnapshot: String,
)

@Entity(tableName = "voice_clips")
data class VoiceClipEntity(
    @PrimaryKey val phraseId: String,
    /** 앱 내부 voice 폴더 기준 상대 파일 이름. 절대 경로를 저장하지 않는다. */
    val fileName: String,
    val durationMs: Long,
    val enabled: Boolean,
    val createdAt: Long,
)

/** 30초 컨디션 체크. 사용자 입력(SELF_REPORTED)이며 진단 결과가 아니다. 미응답은 null. */
@Entity(tableName = "condition_checks")
data class ConditionCheckEntity(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val sleep: Int?,
    val body: Int?,
    val dizzy: Int?,
    val skipped: Boolean,
    val origin: String,
)
