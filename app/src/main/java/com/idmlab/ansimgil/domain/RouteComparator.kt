package com.idmlab.ansimgil.domain

sealed interface AvoidanceStatus {
    /** 우회 적용 구간이 기존 경로에 없어 우회가 필요 없음. */
    data object NotNeeded : AvoidanceStatus

    /** 모든 우회 대상 구간을 피하는 경로를 찾음. */
    data class Found(val plan: RoutePlan, val extraMinutes: Int, val extraMeters: Double) : AvoidanceStatus

    /** 우회 대상 구간을 모두 피하는 후보가 없음. */
    data object NotFound : AvoidanceStatus
}

data class RouteComparison(
    val baseline: RoutePlan,
    val avoidance: AvoidanceStatus,
    /** 기존 경로가 지나는 구간 중 우회 적용이 켜진 구간. */
    val zonesToAvoid: List<CautionZone>,
)

object RouteComparator {

    fun passedZoneIds(candidate: RouteCandidate, zones: List<CautionZone>): List<String> =
        zones.filter { zone ->
            val c = zone.diagramPoint ?: return@filter false
            Geometry.passesZone(candidate.points, c, zone.radiusMeters)
        }.map { it.id }

    fun toPlan(candidate: RouteCandidate, kind: RouteKind, zones: List<CautionZone>): RoutePlan {
        val passed = passedZoneIds(candidate, zones)
        val avoided = zones.filter { it.avoidEnabled && it.diagramPoint != null && it.id !in passed }.map { it.id }
        return RoutePlan(
            candidate = candidate,
            kind = kind,
            lengthMeters = Geometry.length(candidate.points),
            passedZoneIds = passed,
            avoidedZoneIds = avoided,
        )
    }

    /**
     * 기존 경로 = 소요시간이 가장 짧은 후보.
     * 우회 경로 = 기존 경로가 지나는 '우회 적용' 구간을 하나도 지나지 않는 후보 중 가장 빠른 것.
     * 하나만 피하고 모두 피했다고 표시하지 않도록 모든 대상 구간을 검사한다.
     */
    fun compare(candidates: List<RouteCandidate>, zones: List<CautionZone>): RouteComparison? {
        if (candidates.isEmpty()) return null
        val sorted = candidates.sortedWith(compareBy({ it.scenarioMinutes }, { Geometry.length(it.points) }))
        val baseCandidate = sorted.first()
        val baseline = toPlan(baseCandidate, RouteKind.BASELINE, zones)
        val avoidTargets = zones.filter { it.avoidEnabled && it.id in baseline.passedZoneIds }
        if (avoidTargets.isEmpty()) {
            return RouteComparison(baseline, AvoidanceStatus.NotNeeded, emptyList())
        }
        val targetIds = avoidTargets.map { it.id }.toSet()
        val detour = sorted.drop(1).firstOrNull { cand ->
            passedZoneIds(cand, zones).none { it in targetIds }
        }
        if (detour == null) {
            return RouteComparison(baseline, AvoidanceStatus.NotFound, avoidTargets)
        }
        val plan = toPlan(detour, RouteKind.AVOIDANCE, zones)
        return RouteComparison(
            baseline = baseline,
            avoidance = AvoidanceStatus.Found(
                plan = plan,
                extraMinutes = plan.minutes - baseline.minutes,
                extraMeters = plan.lengthMeters - baseline.lengthMeters,
            ),
            zonesToAvoid = avoidTargets,
        )
    }
}
