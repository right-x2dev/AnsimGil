import Foundation

/// 자율 운전 약속. 법적 조건부 면허가 아니다.
public enum PledgeType: String, Codable, CaseIterable, Sendable {
    case daytime, maxTwoHours, nearHome

    public var title: String {
        switch self {
        case .daytime: "낮 시간에 운전하기"
        case .maxTwoHours: "한 번에 2시간 넘기지 않기"
        case .nearHome: "집 근처에서 운전하기"
        }
    }

    public var detail: String {
        switch self {
        case .daytime: "해가 있을 때만 운전해요"
        case .maxTwoHours: "2시간마다 쉬어 가요"
        case .nearHome: "정한 반경 안에서 운전해요"
        }
    }
}

public struct PledgeSettings: Codable, Hashable, Sendable {
    public var enabled: Set<PledgeType> = []
    public var radiusKm: Int = 10
    public init() {}
}

public enum PledgeStatus: Sendable {
    case checkedOK, checkedMissed, unchecked
    public var label: String {
        switch self {
        case .checkedOK: "지켰어요"
        case .checkedMissed: "다시 살펴봐요"
        case .unchecked: "아직 확인하지 않았어요"
        }
    }
}

public enum PledgeChecker {
    /// 최근 30일 실제 운전 기록(직접 운전 확인)으로 약속을 확인한다. 기록이 없으면 미확인으로 둔다.
    /// 모의주행으로는 판정하지 않는다. 집 근처 약속은 기준 위치를 정하는 기능이 없어 미확인으로 둔다.
    public static func status(_ type: PledgeType, measured: [MeasuredTrip], now: Date) -> PledgeStatus {
        let from = now.addingTimeInterval(-30 * 86400)
        let trips = measured.filter { $0.countsAsDriving && $0.start >= from && $0.start <= now }
        guard !trips.isEmpty else { return .unchecked }
        switch type {
        case .daytime: return trips.contains { $0.nightDistanceMeters > 0 } ? .checkedMissed : .checkedOK
        case .maxTwoHours: return trips.contains { $0.duration > RestReminder.continuousLimitSeconds } ? .checkedMissed : .checkedOK
        case .nearHome: return .unchecked
        }
    }
}

/// 안심 노력 할인 예시 항목. 독립된 예시 평가 자료이며 실제 기록과 연결하지 않는다.
public struct BenefitItem: Hashable, Sendable {
    public var name: String
    public var maxPoints: Int
    public var examplePoints: Int
}

public struct BenefitExample: Sendable {
    public var items: [BenefitItem]
    public var maxTotal: Int { items.reduce(0) { $0 + $1.maxPoints } }
    public var exampleTotal: Int { items.reduce(0) { $0 + $1.examplePoints } }
    /// 사업안의 예시 기준. 할인 확정이 아니다.
    public static let exampleThreshold = 70
    public var meetsExampleThreshold: Bool { exampleTotal >= Self.exampleThreshold }

    public static let demo = BenefitExample(items: [
        BenefitItem(name: "등록 구간 우회 선택", maxPoints: 25, examplePoints: 22),
        BenefitItem(name: "위험 시간 회피", maxPoints: 20, examplePoints: 14),
        BenefitItem(name: "개인 기준선 개선", maxPoints: 20, examplePoints: 16),
        BenefitItem(name: "컨디션 체크 참여", maxPoints: 15, examplePoints: 12),
        BenefitItem(name: "휴식 준수", maxPoints: 10, examplePoints: 8),
        BenefitItem(name: "운전 중 휴대폰 미사용 (이 앱 화면 조작 기준)", maxPoints: 10, examplePoints: 8),
    ])
}

/// 내 앱 기록으로 매긴 안심 노력 점수(노션 2번 5항). 측정할 수 있는 항목만 점수를 매기고,
/// 실제 운전 측정이 필요한 항목은 '측정 전'으로 둔다. 모든 항목이 없으면 총점을 만들지 않는다.
public struct MeasuredBenefitItem: Hashable, Sendable {
    public enum Status: Hashable, Sendable {
        case measured(points: Int, basis: String)
        case notMeasured(reason: String)
    }
    public var name: String
    public var maxPoints: Int
    public var status: Status

    public var points: Int? { if case let .measured(p, _) = status { p } else { nil } }
}

public enum BenefitCalculator {
    public static let periodDays = 30
    /// 출발 전 체크로 인정하는 시간(출발 3시간 전부터 출발 시각까지).
    public static let checkWindow: TimeInterval = 3 * 3600
    /// 월 포인트 = 측정 항목 점수 × 10 (예시 환산, 현금 가치 없음).
    public static let pointsPerScore = 10

    public static func items(trips: [TripRecord], checks: [ConditionCheck], measured: [MeasuredTrip] = [], now: Date) -> [MeasuredBenefitItem] {
        let from = now.addingTimeInterval(-Double(periodDays) * 86400)
        let recent = trips.filter { $0.startedAt >= from && $0.startedAt <= now }
        let driving = measured.filter { $0.countsAsDriving && $0.start >= from && $0.start <= now }
        return [
            routeChoice(recent),
            riskyTime(driving),
            baselineImprovement(measured, now: now),
            conditionParticipation(recent, checks: checks),
            rest(driving),
            phone(driving),
        ]
    }

    /// 야간 주행 비율이 낮을수록 높다. 비·눈 날씨는 아직 반영하지 않는다.
    static func riskyTime(_ driving: [MeasuredTrip]) -> MeasuredBenefitItem {
        let name = "위험 시간 회피", max = 20
        let total = driving.reduce(0) { $0 + $1.distanceMeters }
        guard total > 0 else { return MeasuredBenefitItem(name: name, maxPoints: max, status: .notMeasured(reason: "실제 운전 기록이 필요해요")) }
        let night = driving.reduce(0) { $0 + $1.nightDistanceMeters }
        let pts = Int((Double(max) * (1 - night / total)).rounded())
        return MeasuredBenefitItem(name: name, maxPoints: max, status: .measured(points: pts,
            basis: "실제 주행 \(Fmt.distance(total)) 중 야간 \(Fmt.distance(night)) (비·눈 날씨는 아직 반영 안 함)"))
    }

    /// 첫 30일 기준선 대비 100km당 급가속·급감속 변화. 변화 없음 10점, 20% 줄면 20점, 20% 늘면 0점.
    static func baselineImprovement(_ measured: [MeasuredTrip], now: Date) -> MeasuredBenefitItem {
        let name = "개인 기준선 개선", max = 20
        switch MeasuredStats.baseline(measured, now: now) {
        case .none:
            return MeasuredBenefitItem(name: name, maxPoints: max, status: .notMeasured(reason: "실제 운전 기록 30일이 필요해요"))
        case let .collecting(day, _):
            return MeasuredBenefitItem(name: name, maxPoints: max, status: .notMeasured(reason: "기준선을 모으는 중이에요 (\(day)일째 / 30일)"))
        case let .compared(c):
            let scores: [Double] = c.metrics.compactMap { m in
                switch m.change {
                case .insufficientData: return nil
                case .noneBoth: return 20
                case .newThisPeriod: return 5
                case let .percent(p): return Swift.min(20, Swift.max(0, 10 - p / 2))
                }
            }
            guard !scores.isEmpty else {
                return MeasuredBenefitItem(name: name, maxPoints: max, status: .notMeasured(reason: "비교할 거리가 아직 부족해요 (각 기간 50km 이상)"))
            }
            let pts = Int((scores.reduce(0, +) / Double(scores.count)).rounded())
            let basis = c.metrics.map { "\($0.name) " + ShareComposer.describe($0.change, prev: $0.previousPer100, recent: $0.recentPer100) }.joined(separator: " · ")
            return MeasuredBenefitItem(name: name, maxPoints: max, status: .measured(points: pts, basis: basis))
        }
    }

    static func rest(_ driving: [MeasuredTrip]) -> MeasuredBenefitItem {
        let name = "휴식 준수", max = 10
        guard !driving.isEmpty else { return MeasuredBenefitItem(name: name, maxPoints: max, status: .notMeasured(reason: "실제 연속 운전 기록이 필요해요")) }
        let ok = driving.filter { $0.duration <= RestReminder.continuousLimitSeconds }.count
        let pts = Int((Double(max) * Double(ok) / Double(driving.count)).rounded())
        return MeasuredBenefitItem(name: name, maxPoints: max, status: .measured(points: pts, basis: "실제 주행 \(driving.count)회 중 2시간 안에 멈춘 주행 \(ok)회"))
    }

    static func phone(_ driving: [MeasuredTrip]) -> MeasuredBenefitItem {
        let name = "운전 중 휴대폰 미사용", max = 10
        guard !driving.isEmpty else { return MeasuredBenefitItem(name: name, maxPoints: max, status: .notMeasured(reason: "실제 운전 중 화면 기록이 필요해요")) }
        let ok = driving.filter { $0.interactionsWhileMoving == 0 }.count
        let pts = Int((Double(max) * Double(ok) / Double(driving.count)).rounded())
        return MeasuredBenefitItem(name: name, maxPoints: max, status: .measured(points: pts, basis: "실제 주행 \(driving.count)회 중 움직이는 동안 이 앱 화면을 누르지 않은 주행 \(ok)회 (다른 앱 사용은 알 수 없어요)"))
    }

    /// 주의 구간이 걸린 주행에서 우회를 고른 비율. 구간과 상관없던 주행은 빼고 센다.
    static func routeChoice(_ trips: [TripRecord]) -> MeasuredBenefitItem {
        let name = "등록 구간 우회 선택", max = 25
        let avoided = trips.filter { $0.routeKind == .avoidance }.count
        let passed = trips.filter { $0.routeKind == .baseline && !$0.passedZoneNames.isEmpty }.count
        let total = avoided + passed
        guard total > 0 else {
            return MeasuredBenefitItem(name: name, maxPoints: max, status: .notMeasured(reason: "주의 구간이 있는 길로 다녀온 기록이 아직 없어요"))
        }
        let pts = Int((Double(max) * Double(avoided) / Double(total)).rounded())
        return MeasuredBenefitItem(name: name, maxPoints: max,
                                   status: .measured(points: pts, basis: "주의 구간이 있던 주행 \(total)회 중 우회 \(avoided)회 (모의주행 포함)"))
    }

    /// 출발 전 3시간 안에 컨디션 체크에 답한 주행의 비율. 건너뛴 체크는 세지 않는다.
    static func conditionParticipation(_ trips: [TripRecord], checks: [ConditionCheck]) -> MeasuredBenefitItem {
        let name = "컨디션 체크 참여", max = 15
        guard !trips.isEmpty else {
            return MeasuredBenefitItem(name: name, maxPoints: max, status: .notMeasured(reason: "주행 기록이 아직 없어요"))
        }
        let answered = checks.filter { !$0.skipped }
        let withCheck = trips.filter { t in
            answered.contains { $0.date <= t.startedAt && $0.date >= t.startedAt.addingTimeInterval(-checkWindow) }
        }.count
        let pts = Int((Double(max) * Double(withCheck) / Double(trips.count)).rounded())
        return MeasuredBenefitItem(name: name, maxPoints: max,
                                   status: .measured(points: pts, basis: "주행 \(trips.count)회 중 출발 전 체크 \(withCheck)회"))
    }

    /// 측정한 항목만 더한 점수와 그 항목들의 만점. 측정 항목이 없으면 nil.
    public static func measuredTotal(_ items: [MeasuredBenefitItem]) -> (points: Int, max: Int)? {
        let measured = items.filter { $0.points != nil }
        guard !measured.isEmpty else { return nil }
        return (measured.reduce(0) { $0 + ($1.points ?? 0) }, measured.reduce(0) { $0 + $1.maxPoints })
    }

    public static func monthlyPoints(_ items: [MeasuredBenefitItem]) -> Int? {
        measuredTotal(items).map { $0.points * pointsPerScore }
    }
}

/// 교통안전교육·인지 검사 참여 기록(직접 입력). 확인 서류가 아니다.
public enum HealthCheckKind: String, Codable, CaseIterable, Sendable {
    case safetyEducation, cognitiveCheck

    public var title: String {
        switch self {
        case .safetyEducation: "고령 운전자 교통안전교육"
        case .cognitiveCheck: "치매안심센터 인지 검사"
        }
    }
}

public struct PartnerIdea: Hashable, Sendable {
    public var title: String
    public var detail: String
}

public enum PartnerIdeas {
    public static let all: [PartnerIdea] = [
        PartnerIdea(title: "개선 노력 보상", detail: "첫 한 달 기준선보다 나아지면 보상하는 구상이에요."),
        PartnerIdea(title: "자율 운전 약속", detail: "낮 시간 운전처럼 스스로 정한 약속을 지키면 추가 혜택을 주는 구상이에요."),
        PartnerIdea(title: "벌주지 않는 경고", detail: "주의 안내 뒤 2주 안에 운전 습관을 바꾸면 혜택을 유지하는 구상이에요."),
        PartnerIdea(title: "건강 체크 연계", detail: "고령 운전자 교통안전교육 이수, 치매안심센터 인지 검사 참여와 연결하는 구상이에요."),
        PartnerIdea(title: "가족 결합", detail: "가족이 함께 가입하면 혜택을 더하는 구상이에요."),
        PartnerIdea(title: "이동 크레딧", detail: "운전을 줄이거나 면허를 반납하면 이동 서비스에 쓸 크레딧으로 바꾸는 구상이에요."),
    ]
}

/// 쉬운 주차장 예시. 확인되지 않은 조건은 nil(정보 없음).
public struct ParkingExample: Hashable, Sendable {
    public var name: String
    public var entranceWidth: String?
    public var turningSpace: String?
    public var reversingBurden: String?
    public var walkMinutes: Int?
    public var frontParkingAllowed: Bool?
    public var forwardExitPossible: Bool?
}

public enum ParkingExamples {
    public static let all: [ParkingExample] = [
        ParkingExample(name: "예시 병원 지상 주차장", entranceWidth: "넓음", turningSpace: "넉넉함", reversingBurden: "낮음", walkMinutes: 2, frontParkingAllowed: true, forwardExitPossible: true),
        ParkingExample(name: "예시 공영 주차장", entranceWidth: "보통", turningSpace: "보통", reversingBurden: "보통", walkMinutes: 6, frontParkingAllowed: true, forwardExitPossible: nil),
        ParkingExample(name: "예시 상가 지하 주차장", entranceWidth: "좁음", turningSpace: nil, reversingBurden: "높음", walkMinutes: 4, frontParkingAllowed: nil, forwardExitPossible: false),
    ]
}

public struct ProductExample: Hashable, Sendable {
    public var name: String
    public var detail: String
    /// 예시 가격(원). 실제 판매가가 아니다.
    public var examplePriceWon: Int?
}

public enum StoreExamples {
    public static let products: [ProductExample] = [
        ProductExample(name: "어르신 운전 중 차량 스티커", detail: "뒤 차량에 천천히 운전 중임을 알리는 반사 스티커 예시예요.", examplePriceWon: 9900),
        ProductExample(name: "페달 구분 스티커", detail: "가속·브레이크 페달 위치를 색과 글자로 구분하는 스티커 예시예요.", examplePriceWon: 6900),
        ProductExample(name: "큰 글씨 차량용 휴대폰 거치대", detail: "화면을 눈높이에 고정하는 거치대 예시예요.", examplePriceWon: nil),
    ]
}

/// 구독 구상. 노션 사업안: 1개월 무료 후 월 5,900원. 실제 청구 없음.
public enum SubscriptionPlan {
    public static let freeMonths = 1
    public static let monthlyPriceWon = 5900
    public static let features = [
        "주의 구간 등록과 우회 경로 비교",
        "1km·500m·200m 미리 안내와 회전 상황 안내",
        "가족 목소리 안내",
        "출발 시간 추천과 컨디션 체크",
        "개인 기준선 비교와 월간 가족 리포트",
    ]
}
