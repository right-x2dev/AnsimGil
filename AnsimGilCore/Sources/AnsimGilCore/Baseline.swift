import Foundation

/// 한 기간의 주행 집계. 출처가 다른 기간끼리는 비교·합산하지 않는다.
public struct PeriodStats: Sendable, Hashable {
    public var label: String
    public var start: Date
    public var end: Date
    public var distanceKm: Double
    public var hardAccelCount: Int
    public var hardBrakeCount: Int
    public var nightDistanceKm: Double
    public var origin: DataOrigin

    public func per100Km(_ count: Int) -> Double? { distanceKm > 0 ? Double(count) / distanceKm * 100 : nil }
    public var nightRatio: Double? { distanceKm > 0 ? nightDistanceKm / distanceKm : nil }
}

public enum MetricChange: Sendable, Equatable {
    /// 양쪽 중 하나라도 유효 거리가 기준 미만. 변화율을 계산하지 않는다.
    case insufficientData
    /// 이전 기간 0회에서 이번 기간에 새로 생김. 무한대 변화율을 쓰지 않는다.
    case newThisPeriod
    /// 두 기간 모두 0회.
    case noneBoth
    /// 변화율(%). 음수면 감소.
    case percent(Double)
}

public struct MetricComparison: Sendable {
    public var name: String
    public var previousCount: Int
    public var recentCount: Int
    public var previousPer100: Double?
    public var recentPer100: Double?
    public var change: MetricChange
}

public struct BaselineComparison: Sendable {
    public var previous: PeriodStats
    public var recent: PeriodStats
    public var metrics: [MetricComparison]
}

/// 개인 기준선 비교. 100km당 횟수 = 이벤트 수 ÷ 유효 거리(km) × 100.
/// 양쪽 유효 거리가 각각 50km 미만이면 변화율 계산을 보류한다. 거리가 0이면 나누지 않는다.
public enum BaselineCalculator {
    public static let minDistanceKm = 50.0
    public static let baselineDays = 30

    /// 출처가 다르면 nil(비교하지 않음).
    public static func compare(previous: PeriodStats, recent: PeriodStats) -> BaselineComparison? {
        guard previous.origin == recent.origin else { return nil }
        let enough = previous.distanceKm >= minDistanceKm && recent.distanceKm >= minDistanceKm
        func metric(_ name: String, _ prev: Int, _ rec: Int) -> MetricComparison {
            let p100 = previous.per100Km(prev), r100 = recent.per100Km(rec)
            let change: MetricChange
            if !enough || p100 == nil || r100 == nil { change = .insufficientData }
            else if prev == 0 && rec == 0 { change = .noneBoth }
            else if prev == 0 { change = .newThisPeriod }
            else { change = .percent((r100! - p100!) / p100! * 100) }
            return MetricComparison(name: name, previousCount: prev, recentCount: rec, previousPer100: p100, recentPer100: r100, change: change)
        }
        return BaselineComparison(previous: previous, recent: recent, metrics: [
            metric("급가속", previous.hardAccelCount, recent.hardAccelCount),
            metric("급감속", previous.hardBrakeCount, recent.hardBrakeCount),
        ])
    }
}

/// 월간 비교용 예시 자료. 실제 측정 기록과 별도로 둔다.
/// 기간은 기준일 전날까지로 잡아 미래 날짜가 보이지 않게 한다.
public enum ExampleRecords {
    public static func previous(reference: Date) -> PeriodStats {
        let cal = AppTime.calendar
        let day = cal.startOfDay(for: reference)
        return PeriodStats(label: "이전 30일", start: cal.date(byAdding: .day, value: -60, to: day)!,
                           end: cal.date(byAdding: .day, value: -31, to: day)!, distanceKm: 600,
                           hardAccelCount: 12, hardBrakeCount: 18, nightDistanceKm: 120, origin: .fixture)
    }

    public static func recent(reference: Date) -> PeriodStats {
        let cal = AppTime.calendar
        let day = cal.startOfDay(for: reference)
        return PeriodStats(label: "최근 30일", start: cal.date(byAdding: .day, value: -30, to: day)!,
                           end: cal.date(byAdding: .day, value: -1, to: day)!, distanceKm: 600,
                           hardAccelCount: 9, hardBrakeCount: 12, nightDistanceKm: 60, origin: .fixture)
    }

    public static func comparison(reference: Date) -> BaselineComparison {
        BaselineCalculator.compare(previous: previous(reference: reference), recent: recent(reference: reference))!
    }
}

/// 가족 리포트의 '살펴볼 점과 제안'(노션 2번 4항: 판단 근거와 개선 제안을 함께 표시).
/// 운전 가능 여부나 위험 등급을 판정하지 않고, 수치 근거와 함께 할 수 있는 일을 제안한다.
public struct ReportInsight: Sendable, Hashable {
    public enum Tone: Sendable { case keepGoing, lookTogether, notEnough }
    public var title: String
    public var basis: String
    public var suggestion: String
    public var tone: Tone
}

public enum ReportInsights {
    public static func make(_ c: BaselineComparison) -> [ReportInsight] {
        var out: [ReportInsight] = []
        if let pn = c.previous.nightRatio, let rn = c.recent.nightRatio {
            let basis = "야간 주행 비율 \(Fmt.pct(pn * 100)) → \(Fmt.pct(rn * 100)) (각 기간 \(Fmt.km(c.previous.distanceKm)) · \(Fmt.km(c.recent.distanceKm)) 기준)"
            if c.previous.distanceKm < BaselineCalculator.minDistanceKm || c.recent.distanceKm < BaselineCalculator.minDistanceKm {
                out.append(ReportInsight(title: "야간 운전", basis: basis, suggestion: "기록이 더 쌓이면 다시 살펴봐요.", tone: .notEnough))
            } else if rn < pn {
                out.append(ReportInsight(title: "밤 운전이 줄었어요", basis: basis,
                                         suggestion: "해 지기 전에 출발하는 지금 습관을 이어가요.", tone: .keepGoing))
            } else if rn > pn {
                out.append(ReportInsight(title: "밤 운전이 늘었어요", basis: basis,
                                         suggestion: "자주 가는 곳은 해 지기 전에 다녀오도록 출발 시간을 함께 정해 보세요.", tone: .lookTogether))
            }
        }
        for m in c.metrics {
            let basis = "100km당 \(Fmt.num(m.previousPer100)) → \(Fmt.num(m.recentPer100))회"
            switch m.change {
            case .insufficientData:
                out.append(ReportInsight(title: m.name, basis: "비교할 기록이 아직 부족해요", suggestion: "기록이 더 쌓이면 다시 살펴봐요.", tone: .notEnough))
            case .noneBoth:
                continue
            case .newThisPeriod:
                out.append(ReportInsight(title: "\(m.name) 기록이 생겼어요", basis: "이전 기간 0회 → 이번 기간 \(m.recentCount)회",
                                         suggestion: "어느 길에서 생겼는지 함께 이야기해 보세요.", tone: .lookTogether))
            case let .percent(v):
                if v < 0 {
                    out.append(ReportInsight(title: "\(m.name)이 줄었어요", basis: "\(basis), \(Fmt.pct(abs(v))) 감소",
                                             suggestion: "지금처럼 미리 속도를 줄이는 습관을 이어가요.", tone: .keepGoing))
                } else if v > 0 {
                    let tip = m.name == "급감속"
                        ? "자주 가는 길에 갑자기 멈추게 되는 곳이 있는지 함께 살펴보고, 주의 구간으로 등록해 보세요."
                        : "출발할 때 천천히 가속하도록 함께 이야기해 보세요."
                    out.append(ReportInsight(title: "\(m.name)이 늘었어요", basis: "\(basis), \(Fmt.pct(v)) 증가", suggestion: tip, tone: .lookTogether))
                }
            }
        }
        return out
    }
}

public enum Fmt {
    public static func num(_ v: Double?) -> String {
        guard let v else { return "-" }
        return v == v.rounded() ? String(format: "%.0f", v) : String(format: "%.1f", v)
    }

    public static func pct(_ v: Double) -> String {
        let s = String(format: "%.1f%%", v)
        return s.hasSuffix(".0%") ? String(s.dropLast(3)) + "%" : s
    }

    public static func km(_ v: Double) -> String { String(format: "%.0fkm", v) }

    public static func distance(_ meters: Double) -> String {
        if meters >= 1000 { return String(format: "%.1fkm", meters / 1000) }
        return "\(Int((meters / 10).rounded() * 10))m"
    }

    public static func minutes(_ seconds: Double) -> String {
        let m = Int((seconds / 60).rounded(.up))
        return m <= 0 ? "1분 미만" : "\(m)분"
    }

    public static func won(_ v: Int) -> String {
        let f = NumberFormatter()
        f.numberStyle = .decimal
        return (f.string(from: NSNumber(value: v)) ?? "\(v)") + "원"
    }
}
