package com.idmlab.ansimgil.data

import com.idmlab.ansimgil.domain.CautionZone
import com.idmlab.ansimgil.domain.DataOrigin
import com.idmlab.ansimgil.domain.DiagramPoint
import com.idmlab.ansimgil.domain.FavoritePlace
import com.idmlab.ansimgil.domain.GeoPoint
import com.idmlab.ansimgil.domain.RouteKind
import com.idmlab.ansimgil.domain.TripEndStatus
import com.idmlab.ansimgil.domain.TripRecord
import com.idmlab.ansimgil.domain.VoiceChoice
import com.idmlab.ansimgil.domain.ZoneLocation
import com.idmlab.ansimgil.domain.ZoneReason
import java.time.Instant

private const val SEP = "\u001F"

internal inline fun <reified E : Enum<E>> parseEnum(value: String, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == value } ?: fallback

internal fun joinNames(names: List<String>): String = names.joinToString(SEP)
internal fun splitNames(raw: String): List<String> = if (raw.isEmpty()) emptyList() else raw.split(SEP)

internal fun encodePoints(points: List<DiagramPoint>): String = points.joinToString(";") { "${it.x},${it.y}" }

internal fun CautionZoneEntity.toDomain(): CautionZone? {
    val location: ZoneLocation = when (coordType) {
        "DIAGRAM" -> ZoneLocation.Diagram(DiagramPoint(x ?: return null, y ?: return null))
        "GEO" -> ZoneLocation.Geo(GeoPoint(latitude ?: return null, longitude ?: return null))
        else -> return null
    }
    return CautionZone(
        id = id,
        name = name,
        location = location,
        radiusMeters = radiusMeters,
        reason = parseEnum(reason, ZoneReason.CUSTOM),
        customReason = customReason,
        memo = memo,
        avoidEnabled = avoidEnabled,
        guidanceEnabled = guidanceEnabled,
        voiceChoice = parseEnum(voiceChoice, VoiceChoice.DEFAULT),
        origin = parseEnum(origin, DataOrigin.SELF_REPORTED),
        createdAt = Instant.ofEpochMilli(createdAt),
        updatedAt = Instant.ofEpochMilli(updatedAt),
    )
}

internal fun CautionZone.toEntity(): CautionZoneEntity {
    val diagram = location as? ZoneLocation.Diagram
    val geo = location as? ZoneLocation.Geo
    return CautionZoneEntity(
        id = id,
        name = name,
        coordType = if (diagram != null) "DIAGRAM" else "GEO",
        x = diagram?.point?.x,
        y = diagram?.point?.y,
        latitude = geo?.point?.latitude,
        longitude = geo?.point?.longitude,
        radiusMeters = radiusMeters,
        reason = reason.name,
        customReason = customReason,
        memo = memo,
        avoidEnabled = avoidEnabled,
        guidanceEnabled = guidanceEnabled,
        voiceChoice = voiceChoice.name,
        origin = origin.name,
        createdAt = createdAt.toEpochMilli(),
        updatedAt = updatedAt.toEpochMilli(),
    )
}

internal fun FavoritePlaceEntity.toDomain() = FavoritePlace(id, name, targetPlaceId, Instant.ofEpochMilli(createdAt))

internal fun TripRecordEntity.toDomain() = TripRecord(
    id = id,
    routeKind = parseEnum(routeKind, RouteKind.BASELINE),
    routeId = routeId,
    destinationName = destinationName,
    distanceMeters = distanceMeters,
    scenarioSeconds = scenarioSeconds,
    startedAt = Instant.ofEpochMilli(startedAt),
    endedAt = Instant.ofEpochMilli(endedAt),
    status = parseEnum(status, TripEndStatus.CANCELLED),
    origin = parseEnum(origin, DataOrigin.SIMULATION),
    avoidedZoneNames = splitNames(avoidedZoneNames),
    passedZoneNames = splitNames(passedZoneNames),
    cueCount = cueCount,
)

internal fun TripRecord.toEntity(routePoints: List<DiagramPoint>) = TripRecordEntity(
    id = id,
    routeKind = routeKind.name,
    routeId = routeId,
    destinationName = destinationName,
    distanceMeters = distanceMeters,
    scenarioSeconds = scenarioSeconds,
    startedAt = startedAt.toEpochMilli(),
    endedAt = endedAt.toEpochMilli(),
    status = status.name,
    origin = origin.name,
    avoidedZoneNames = joinNames(avoidedZoneNames),
    passedZoneNames = joinNames(passedZoneNames),
    cueCount = cueCount,
    routeSnapshot = encodePoints(routePoints),
)
