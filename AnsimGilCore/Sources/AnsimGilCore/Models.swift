import Foundation

/// 자료 출처. 비교·점수·공유에서 서로 다른 출처를 합산하지 않는다.
public enum DataOrigin: String, Codable, Sendable {
    case fixture, simulation, measured, selfReported
}

/// 시연 도식 좌표(단위 m). y가 북쪽(위)이다. 실제 위도·경도와 섞지 않는다.
public struct DiagramPoint: Codable, Hashable, Sendable {
    public var x: Double
    public var y: Double
    public init(_ x: Double, _ y: Double) { self.x = x; self.y = y }
}

public enum ZoneReason: String, Codable, CaseIterable, Sendable {
    case narrowView, laneChange, leftTurn, parking, custom

    public var label: String {
        switch self {
        case .narrowView: "시야가 좁아요"
        case .laneChange: "차선 변경이 어려워요"
        case .leftTurn: "좌회전이 부담돼요"
        case .parking: "주차가 어려워요"
        case .custom: "직접 입력"
        }
    }
}

public enum VoiceChoice: String, Codable, CaseIterable, Sendable {
    case standard, family

    public var label: String {
        switch self {
        case .standard: "기본 음성"
        case .family: "가족 음성"
        }
    }
}

public struct CautionZone: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var name: String
    public var point: DiagramPoint
    public var radiusMeters: Double
    public var reason: ZoneReason
    public var customReason: String?
    public var memo: String
    public var avoidEnabled: Bool
    public var guidanceEnabled: Bool
    public var voiceChoice: VoiceChoice
    /// 가족 음성을 고른 경우 어느 가족의 목소리인지(없으면 첫 번째 가족 목소리).
    public var familyVoiceId: String?
    public var origin: DataOrigin
    public var createdAt: Date
    public var updatedAt: Date

    public init(
        id: String = UUID().uuidString, name: String, point: DiagramPoint,
        radiusMeters: Double = ZoneRules.defaultRadius, reason: ZoneReason, customReason: String? = nil,
        memo: String = "", avoidEnabled: Bool = true, guidanceEnabled: Bool = true,
        voiceChoice: VoiceChoice = .standard, familyVoiceId: String? = nil, origin: DataOrigin = .selfReported,
        createdAt: Date = Date(), updatedAt: Date = Date()
    ) {
        self.id = id; self.name = name; self.point = point; self.radiusMeters = radiusMeters
        self.reason = reason; self.customReason = customReason; self.memo = memo
        self.avoidEnabled = avoidEnabled; self.guidanceEnabled = guidanceEnabled
        self.voiceChoice = voiceChoice; self.familyVoiceId = familyVoiceId; self.origin = origin
        self.createdAt = createdAt; self.updatedAt = updatedAt
    }

    public var reasonText: String {
        if reason == .custom, let c = customReason?.trimmingCharacters(in: .whitespaces), !c.isEmpty { return c }
        return reason.label
    }
}

public enum ZoneRules {
    public static let nameMax = 30
    public static let memoMax = 150
    public static let customReasonMax = 30
    public static let defaultRadius = 100.0
    public static let minRadius = 50.0
    public static let maxRadius = 300.0
}

public enum ZoneField: Hashable, Sendable { case name, location, customReason, memo }

/// 저장 전 검사. 빈 결과면 저장 가능.
public func validateZoneDraft(
    name: String, point: DiagramPoint?, reason: ZoneReason, customReason: String, memo: String
) -> [ZoneField: String] {
    var errors: [ZoneField: String] = [:]
    let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
    if trimmed.isEmpty { errors[.name] = "구간 이름을 입력해 주세요" }
    else if trimmed.count > ZoneRules.nameMax { errors[.name] = "이름은 \(ZoneRules.nameMax)자까지 쓸 수 있어요" }
    if point == nil { errors[.location] = "도로 그림에서 위치를 골라 주세요" }
    if reason == .custom {
        let c = customReason.trimmingCharacters(in: .whitespacesAndNewlines)
        if c.isEmpty { errors[.customReason] = "이유를 직접 적어 주세요" }
        else if c.count > ZoneRules.customReasonMax { errors[.customReason] = "이유는 \(ZoneRules.customReasonMax)자까지 쓸 수 있어요" }
    }
    if memo.count > ZoneRules.memoMax { errors[.memo] = "메모는 \(ZoneRules.memoMax)자까지 쓸 수 있어요" }
    return errors
}

public enum PlaceKind: String, Codable, Sendable {
    case home, hospital, market, custom
    public var label: String {
        switch self {
        case .home: "집"
        case .hospital: "병원"
        case .market: "시장"
        case .custom: "직접 저장"
        }
    }
}

public struct Place: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var name: String
    public var kind: PlaceKind
    public var point: DiagramPoint
    public var origin: DataOrigin
    public init(id: String, name: String, kind: PlaceKind, point: DiagramPoint, origin: DataOrigin) {
        self.id = id; self.name = name; self.kind = kind; self.point = point; self.origin = origin
    }
}

/// 사용자가 이름을 붙여 저장한 즐겨찾기. 위치는 시연 장소(targetPlaceId)를 가리킨다.
public struct FavoritePlace: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var name: String
    public var targetPlaceId: String
    public var createdAt: Date
    public init(id: String = UUID().uuidString, name: String, targetPlaceId: String, createdAt: Date = Date()) {
        self.id = id; self.name = name; self.targetPlaceId = targetPlaceId; self.createdAt = createdAt
    }
}

public enum RouteKind: String, Codable, Sendable {
    case baseline, avoidance
    public var title: String {
        switch self {
        case .baseline: "기존 경로"
        case .avoidance: "등록 구간 우회"
        }
    }
}

/// 경로 제공자가 돌려주는 후보. 외부 SDK 객체 대신 필요한 값만 담는다.
public struct RouteCandidate: Codable, Hashable, Sendable {
    public var id: String
    public var provider: String
    public var fromPlaceId: String
    public var toPlaceId: String
    public var points: [DiagramPoint]
    /// 시나리오 소요시간. 교통 예측이 아닌 예시 값.
    public var scenarioMinutes: Int
    public var origin: DataOrigin
}

public struct RoutePlan: Codable, Hashable, Sendable {
    public var candidate: RouteCandidate
    public var kind: RouteKind
    public var lengthMeters: Double
    /// 이 경로가 지나는 등록 구간(모든 구간 기준).
    public var passedZoneIds: [String]
    /// 우회 적용 구간 중 이 경로가 피하는 구간.
    public var avoidedZoneIds: [String]
    public var minutes: Int { candidate.scenarioMinutes }
}

public enum TripState: String, Codable, Sendable { case idle, ready, running, paused, arrived, cancelled }

public enum TripEndStatus: String, Codable, Sendable { case arrived, cancelled }

public struct TripRecord: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var routeKind: RouteKind
    public var routeId: String
    public var destinationName: String
    public var distanceMeters: Double
    public var scenarioSeconds: Int
    public var startedAt: Date
    public var endedAt: Date
    public var status: TripEndStatus
    public var origin: DataOrigin
    public var avoidedZoneNames: [String]
    public var passedZoneNames: [String]
    public var cueCount: Int

    public init(id: String, routeKind: RouteKind, routeId: String, destinationName: String, distanceMeters: Double,
                scenarioSeconds: Int, startedAt: Date, endedAt: Date, status: TripEndStatus, origin: DataOrigin,
                avoidedZoneNames: [String], passedZoneNames: [String], cueCount: Int) {
        self.id = id; self.routeKind = routeKind; self.routeId = routeId; self.destinationName = destinationName
        self.distanceMeters = distanceMeters; self.scenarioSeconds = scenarioSeconds; self.startedAt = startedAt
        self.endedAt = endedAt; self.status = status; self.origin = origin; self.avoidedZoneNames = avoidedZoneNames
        self.passedZoneNames = passedZoneNames; self.cueCount = cueCount
    }
}
