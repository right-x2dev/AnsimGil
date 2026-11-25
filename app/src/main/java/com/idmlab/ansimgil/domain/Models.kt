package com.idmlab.ansimgil.domain

import java.time.Instant

/** 자료 출처. 비교·점수·공유에서 서로 다른 출처를 합산하지 않는다. */
enum class DataOrigin { FIXTURE, SIMULATION, MEASURED, SELF_REPORTED }

/** 시연 도식 좌표(단위 m). 실제 위도·경도와 섞지 않는다. */
data class DiagramPoint(val x: Double, val y: Double)

/** 실제 위도·경도. P2 실제 위치 연동에서 사용한다. */
data class GeoPoint(val latitude: Double, val longitude: Double)

sealed interface ZoneLocation {
    data class Diagram(val point: DiagramPoint) : ZoneLocation
    data class Geo(val point: GeoPoint) : ZoneLocation
}

enum class ZoneReason(val label: String) {
    NARROW_VIEW("시야가 좁아요"),
    LANE_CHANGE("차선 변경이 어려워요"),
    LEFT_TURN("좌회전이 부담돼요"),
    PARKING("주차가 어려워요"),
    CUSTOM("직접 입력"),
}

enum class VoiceChoice(val label: String) {
    DEFAULT("기본 음성"),
    FAMILY("가족 음성"),
}

data class CautionZone(
    val id: String,
    val name: String,
    val location: ZoneLocation,
    val radiusMeters: Double,
    val reason: ZoneReason,
    val customReason: String?,
    val memo: String,
    val avoidEnabled: Boolean,
    val guidanceEnabled: Boolean,
    val voiceChoice: VoiceChoice,
    val origin: DataOrigin,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val diagramPoint: DiagramPoint?
        get() = (location as? ZoneLocation.Diagram)?.point

    val reasonText: String
        get() = if (reason == ZoneReason.CUSTOM && !customReason.isNullOrBlank()) customReason else reason.label
}

object ZoneRules {
    const val NAME_MAX = 30
    const val MEMO_MAX = 150
    const val CUSTOM_REASON_MAX = 30
    const val DEFAULT_RADIUS = 100.0
    const val MIN_RADIUS = 50.0
    const val MAX_RADIUS = 300.0
}

enum class ZoneField { NAME, LOCATION, CUSTOM_REASON, MEMO }

/** 저장 전 검사. 비어 있으면 저장 가능. */
fun validateZoneDraft(
    name: String,
    location: ZoneLocation?,
    reason: ZoneReason,
    customReason: String,
    memo: String,
): Map<ZoneField, String> {
    val errors = linkedMapOf<ZoneField, String>()
    val trimmed = name.trim()
    if (trimmed.isEmpty()) errors[ZoneField.NAME] = "구간 이름을 입력해 주세요"
    else if (trimmed.length > ZoneRules.NAME_MAX) errors[ZoneField.NAME] = "이름은 ${ZoneRules.NAME_MAX}자까지 쓸 수 있어요"
    if (location == null) errors[ZoneField.LOCATION] = "도로 그림에서 위치를 골라 주세요"
    if (reason == ZoneReason.CUSTOM) {
        val c = customReason.trim()
        if (c.isEmpty()) errors[ZoneField.CUSTOM_REASON] = "이유를 직접 적어 주세요"
        else if (c.length > ZoneRules.CUSTOM_REASON_MAX) errors[ZoneField.CUSTOM_REASON] = "이유는 ${ZoneRules.CUSTOM_REASON_MAX}자까지 쓸 수 있어요"
    }
    if (memo.length > ZoneRules.MEMO_MAX) errors[ZoneField.MEMO] = "메모는 ${ZoneRules.MEMO_MAX}자까지 쓸 수 있어요"
    return errors
}

enum class PlaceKind(val label: String) { HOME("집"), HOSPITAL("병원"), MARKET("시장"), CUSTOM("직접 저장") }

/** 목적지. 시연 목적지는 도식 좌표를 쓴다. */
data class Place(
    val id: String,
    val name: String,
    val kind: PlaceKind,
    val point: DiagramPoint,
    val origin: DataOrigin,
)

/** 사용자가 이름을 붙여 저장한 즐겨찾기. 실제 위치는 시연 장소(targetPlaceId)를 가리킨다. */
data class FavoritePlace(
    val id: String,
    val name: String,
    val targetPlaceId: String,
    val createdAt: Instant,
)

enum class RouteKind(val title: String) {
    BASELINE("기존 경로"),
    AVOIDANCE("등록 구간 우회"),
}

/** 경로 제공자가 돌려주는 후보. 외부 SDK 객체 대신 필요한 값만 담는다. */
data class RouteCandidate(
    val id: String,
    val provider: String,
    val fromPlaceId: String,
    val toPlaceId: String,
    val points: List<DiagramPoint>,
    /** 시나리오 소요시간. 교통 예측이 아닌 예시 값. */
    val scenarioMinutes: Int,
    val origin: DataOrigin,
)

data class RoutePlan(
    val candidate: RouteCandidate,
    val kind: RouteKind,
    val lengthMeters: Double,
    /** 이 경로가 지나는 등록 구간(모든 구간 기준). */
    val passedZoneIds: List<String>,
    /** 우회 대상(우회 적용)이면서 이 경로가 피하는 구간. */
    val avoidedZoneIds: List<String>,
) {
    val minutes: Int get() = candidate.scenarioMinutes
}

enum class TripState { IDLE, READY, RUNNING, PAUSED, ARRIVED, CANCELLED }

enum class TripEndStatus { ARRIVED, CANCELLED }

data class TripRecord(
    val id: String,
    val routeKind: RouteKind,
    val routeId: String,
    val destinationName: String,
    val distanceMeters: Double,
    val scenarioSeconds: Long,
    val startedAt: Instant,
    val endedAt: Instant,
    val status: TripEndStatus,
    val origin: DataOrigin,
    val avoidedZoneNames: List<String>,
    val passedZoneNames: List<String>,
    val cueCount: Int,
)
