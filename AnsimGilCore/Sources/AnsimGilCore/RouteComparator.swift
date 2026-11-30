import Foundation

public enum AvoidanceStatus: Sendable {
    /// 우회 적용 구간이 기존 경로에 없어 우회가 필요 없음.
    case notNeeded
    /// 모든 우회 대상 구간을 피하는 경로를 찾음.
    case found(plan: RoutePlan, extraMinutes: Int, extraMeters: Double)
    /// 우회 대상 구간을 모두 피하는 후보가 없음.
    case notFound
}

public struct RouteComparison: Sendable {
    public var baseline: RoutePlan
    public var avoidance: AvoidanceStatus
    /// 기존 경로가 지나는 구간 중 우회 적용이 켜진 구간.
    public var zonesToAvoid: [CautionZone]
}

public enum RouteComparator {
    public static func passedZoneIds(_ candidate: RouteCandidate, zones: [CautionZone]) -> [String] {
        zones.filter { Geometry.passesZone(candidate.points, center: $0.point, radiusMeters: $0.radiusMeters) }.map(\.id)
    }

    public static func plan(_ candidate: RouteCandidate, kind: RouteKind, zones: [CautionZone]) -> RoutePlan {
        let passed = passedZoneIds(candidate, zones: zones)
        let avoided = zones.filter { $0.avoidEnabled && !passed.contains($0.id) }.map(\.id)
        return RoutePlan(candidate: candidate, kind: kind, lengthMeters: Geometry.length(candidate.points),
                         passedZoneIds: passed, avoidedZoneIds: avoided)
    }

    /// 기존 경로 = 소요시간이 가장 짧은 후보.
    /// 우회 경로 = 기존 경로가 지나는 '우회 적용' 구간을 하나도 지나지 않는 후보 중 가장 빠른 것.
    /// 하나만 피하고 모두 피했다고 표시하지 않도록 모든 대상 구간을 검사한다.
    public static func compare(_ candidates: [RouteCandidate], zones: [CautionZone]) -> RouteComparison? {
        guard !candidates.isEmpty else { return nil }
        let sorted = candidates.sorted {
            ($0.scenarioMinutes, Geometry.length($0.points)) < ($1.scenarioMinutes, Geometry.length($1.points))
        }
        let baseline = plan(sorted[0], kind: .baseline, zones: zones)
        let targets = zones.filter { $0.avoidEnabled && baseline.passedZoneIds.contains($0.id) }
        if targets.isEmpty { return RouteComparison(baseline: baseline, avoidance: .notNeeded, zonesToAvoid: []) }
        let targetIds = Set(targets.map(\.id))
        guard let detour = sorted.dropFirst().first(where: { cand in
            passedZoneIds(cand, zones: zones).allSatisfy { !targetIds.contains($0) }
        }) else {
            return RouteComparison(baseline: baseline, avoidance: .notFound, zonesToAvoid: targets)
        }
        let p = plan(detour, kind: .avoidance, zones: zones)
        return RouteComparison(
            baseline: baseline,
            avoidance: .found(plan: p, extraMinutes: p.minutes - baseline.minutes, extraMeters: p.lengthMeters - baseline.lengthMeters),
            zonesToAvoid: targets
        )
    }
}
