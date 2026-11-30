import Foundation

/// 공유 항목. 기본값은 모두 꺼짐. 목적지 이름·월간 요약 등은 각각 별도 항목이며 자동 포함하지 않는다.
public struct ShareSelection: Codable, Hashable, Sendable {
    public var routeChoice = false
    public var zoneNames = false
    public var zoneReasons = false
    public var destinationName = false
    public var monthlySummary = false
    public var periodChange = false
    public var insights = false

    public init() {}

    public var anyPlanSelected: Bool { routeChoice || zoneNames || zoneReasons || destinationName }
    public var anyReportSelected: Bool { monthlySummary || periodChange || insights }
    public var anySelected: Bool { anyPlanSelected || anyReportSelected }
}

/// 공유 원본. 앱 안에서만 쓰고 그대로 내보내지 않는다.
public struct PlanShareSource: Sendable {
    public var routeKind: RouteKind
    public var destinationName: String
    /// 이 계획과 관련된 구간(우회면 피한 구간, 기존 경로면 지나는 구간): (이름, 이유).
    public var zones: [(name: String, reason: String)]
    public init(routeKind: RouteKind, destinationName: String, zones: [(name: String, reason: String)]) {
        self.routeKind = routeKind; self.destinationName = destinationName; self.zones = zones
    }
}

public struct ReportShareSource: Sendable {
    public var originLabel: String
    public var comparison: BaselineComparison
    public init(originLabel: String, comparison: BaselineComparison) {
        self.originLabel = originLabel; self.comparison = comparison
    }
}

/// 허용 목록으로 새로 만든 공유 자료. 미리보기와 실제 공유가 같은 값을 쓴다.
public struct SharePayload: Sendable, Equatable {
    public var lines: [String]
    public var text: String { lines.joined(separator: "\n") }
}

public enum ShareComposer {
    /// 선택한 필드만 골라 새 문장을 만든다. 아무것도 고르지 않았거나 원본이 없으면 nil(외부 출력 없음).
    public static func compose(_ s: ShareSelection, plan: PlanShareSource?, report: ReportShareSource?) -> SharePayload? {
        guard s.anySelected else { return nil }
        var lines: [String] = []
        if let plan { lines += planLines(s, plan) }
        if let report { lines += reportLines(s, report) }
        return lines.isEmpty ? nil : SharePayload(lines: lines)
    }

    private static func planLines(_ s: ShareSelection, _ src: PlanShareSource) -> [String] {
        var lines: [String] = []
        let names = src.zones.map { "'\($0.name)'" }.joined(separator: ", ")
        if s.routeChoice {
            let place = s.destinationName ? "\(src.destinationName) 갈 때는" : "다음 외출 때는"
            switch src.routeKind {
            case .avoidance:
                lines.append(s.zoneNames && !src.zones.isEmpty
                             ? "\(place) \(names)을(를) 피해서 가기로 했어요."
                             : "\(place) 등록한 주의 구간을 피해서 가기로 했어요.")
            case .baseline:
                lines.append(s.zoneNames && !src.zones.isEmpty
                             ? "\(place) 기존 경로로 가면서 \(names) 앞에서 미리 안내를 받기로 했어요."
                             : "\(place) 기존 경로로 가면서 미리 안내를 받기로 했어요.")
            }
        } else if s.destinationName {
            lines.append("목적지: \(src.destinationName)")
        }
        if s.zoneNames && !s.routeChoice && !src.zones.isEmpty {
            lines.append("주의 구간: " + src.zones.map(\.name).joined(separator: ", "))
        }
        if s.zoneReasons && !src.zones.isEmpty {
            var seen = Set<String>()
            let reasons = src.zones.map(\.reason).filter { seen.insert($0).inserted }
            lines.append("주의하는 이유: " + reasons.joined(separator: ", "))
        }
        return lines
    }

    private static func reportLines(_ s: ShareSelection, _ src: ReportShareSource) -> [String] {
        var lines: [String] = []
        let c = src.comparison
        if s.monthlySummary {
            let night = c.recent.nightRatio.map { " · 야간 주행 \(Fmt.pct($0 * 100))" } ?? ""
            lines.append("\(c.recent.label) 운전 요약(\(src.originLabel)): 주행 \(Fmt.km(c.recent.distanceKm))\(night)")
        }
        if s.periodChange {
            for m in c.metrics {
                lines.append("\(m.name): " + describe(m.change, prev: m.previousPer100, recent: m.recentPer100))
            }
        }
        if s.insights {
            for i in ReportInsights.make(c) where i.tone != .notEnough {
                lines.append("· \(i.title) (\(i.basis)) → \(i.suggestion)")
            }
        }
        return lines
    }

    public static func describe(_ change: MetricChange, prev: Double?, recent: Double?) -> String {
        switch change {
        case .insufficientData: return "비교할 기록이 아직 부족해요"
        case .newThisPeriod: return "이번 기간에 기록이 생겼어요"
        case .noneBoth: return "두 기간 모두 기록이 없어요"
        case let .percent(v):
            let dir = v < 0 ? "줄었어요" : (v > 0 ? "늘었어요" : "같아요")
            let detail = (prev != nil && recent != nil) ? "100km당 \(Fmt.num(prev))회 → \(Fmt.num(recent))회, " : ""
            return "\(detail)\(Fmt.pct(abs(v))) \(dir)"
        }
    }
}
