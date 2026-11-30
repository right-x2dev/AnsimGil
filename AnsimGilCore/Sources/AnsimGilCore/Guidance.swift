import Foundation

/// 안내 문구. 같은 위치·같은 문장으로 기본 음성과 가족 녹음을 재생한다.
/// recordable이 true인 문구만 가족 음성으로 녹음할 수 있다.
public enum PhraseID: String, Codable, CaseIterable, Sendable {
    // 주의 구간
    case cautionNotice1km, cautionNearIntersection, cautionNearGeneral
    case closeNarrowView, closeLaneChange, closeLeftTurn, closeParking, closeCustom
    // 회전 지점 (노션 2번: 상황 인지 지원·차선 사전 안내)
    case turnNoticeLeft, turnNoticeRight
    case turnLaneLeft, turnLaneRight
    case turnCloseLeft, turnCloseRight
    case arriveSoon
    // 일반
    case tripStart, arrived, restReminder

    public var text: String {
        switch self {
        case .cautionNotice1km: "앞에 등록한 주의 구간이 있어요."
        case .cautionNearIntersection: "곧 교차로예요. 미리 주변을 살펴 주세요."
        case .cautionNearGeneral: "곧 주의 구간이에요. 미리 주변을 살펴 주세요."
        case .closeNarrowView: "앞에 시야가 좁은 교차로예요. 속도를 줄여 주세요."
        case .closeLaneChange: "앞에 차선 변경이 어려운 구간이에요. 미리 차선을 맞춰 주세요."
        case .closeLeftTurn: "앞에 좌회전이 부담되는 교차로예요. 천천히 살펴 주세요."
        case .closeParking: "앞에 주차가 어려운 곳이에요. 천천히 살펴 주세요."
        case .closeCustom: "앞에 등록한 주의 구간이에요. 속도를 줄여 주세요."
        case .turnNoticeLeft: "잠시 뒤 왼쪽으로 가요."
        case .turnNoticeRight: "잠시 뒤 오른쪽으로 가요."
        case .turnLaneLeft: "왼쪽으로 돌 준비를 해요. 지금 왼쪽 차로로 미리 옮겨 주세요."
        case .turnLaneRight: "오른쪽으로 돌 준비를 해요. 지금 오른쪽 차로로 미리 옮겨 주세요."
        case .turnCloseLeft: "곧 왼쪽으로 돌아요. 마주 오는 차와 건너는 사람이 있는지 확인하세요."
        case .turnCloseRight: "곧 오른쪽으로 돌아요. 주변 차량을 살피고, 건너는 사람이 있는지 확인하세요."
        case .arriveSoon: "곧 목적지예요. 주차할 곳을 천천히 살펴 주세요."
        case .tripStart: "안내를 시작할게요."
        case .arrived: "목적지에 도착했어요."
        case .restReminder: "두 시간 동안 운전했어요. 안전한 곳에 멈춘 뒤 쉬어 가세요."
        }
    }

    public var recordable: Bool {
        switch self {
        case .closeNarrowView, .closeLaneChange, .closeLeftTurn, .closeParking, .closeCustom,
             .turnCloseLeft, .turnCloseRight:
            true
        default:
            false
        }
    }

    public static var recordablePhrases: [PhraseID] { allCases.filter(\.recordable) }
}

public enum GuidanceStage: String, Codable, CaseIterable, Sendable {
    case notice1km, near500m, close200m

    public var thresholdMeters: Double {
        switch self {
        case .notice1km: 1000
        case .near500m: 500
        case .close200m: 200
        }
    }

    public var label: String {
        switch self {
        case .notice1km: "1km 전"
        case .near500m: "500m 전"
        case .close200m: "200m 전"
        }
    }
}

/// 안내 대상. 주의 구간 또는 경로의 회전 지점.
public enum GuidanceTargetKind: Hashable, Sendable {
    case zone(reason: ZoneReason, voice: VoiceChoice)
    case turn(TurnDirection)

    public var isZone: Bool { if case .zone = self { true } else { false } }
}

public struct GuidanceTarget: Hashable, Sendable {
    public var id: String
    public var name: String
    public var kind: GuidanceTargetKind
    /// 경로를 따라 잰 위치(m).
    public var alongMeters: Double
    public init(id: String, name: String, kind: GuidanceTargetKind, alongMeters: Double) {
        self.id = id; self.name = name; self.kind = kind; self.alongMeters = alongMeters
    }
}

public struct GuidanceCue: Hashable, Sendable {
    public var sessionId: String
    public var targetId: String
    public var targetName: String
    public var isZone: Bool
    public var stage: GuidanceStage
    public var phrase: PhraseID
    public var voice: VoiceChoice
    public var remainingMeters: Double

    public var key: String { cueKey(sessionId, targetId, stage) }
    public var text: String { phrase.text }
}

public func cueKey(_ sessionId: String, _ targetId: String, _ stage: GuidanceStage) -> String {
    "\(sessionId)|\(targetId)|\(stage.rawValue)"
}

/// 안내 설정. 회전 안내와 회전 직전 음성은 설정에서 바꾼다.
public struct GuidanceOptions: Codable, Hashable, Sendable {
    public var turnGuidanceEnabled: Bool
    public var turnCloseVoice: VoiceChoice
    public init(turnGuidanceEnabled: Bool = true, turnCloseVoice: VoiceChoice = .standard) {
        self.turnGuidanceEnabled = turnGuidanceEnabled; self.turnCloseVoice = turnCloseVoice
    }
}

public enum GuidancePhrases {
    public static func phrase(for stage: GuidanceStage, kind: GuidanceTargetKind) -> PhraseID? {
        switch kind {
        case let .zone(reason, _):
            switch stage {
            case .notice1km: return .cautionNotice1km
            case .near500m: return (reason == .narrowView || reason == .leftTurn) ? .cautionNearIntersection : .cautionNearGeneral
            case .close200m: return closePhrase(reason)
            }
        case let .turn(direction):
            switch (direction, stage) {
            case (.left, .notice1km): return .turnNoticeLeft
            case (.right, .notice1km): return .turnNoticeRight
            case (.left, .near500m): return .turnLaneLeft
            case (.right, .near500m): return .turnLaneRight
            case (.left, .close200m): return .turnCloseLeft
            case (.right, .close200m): return .turnCloseRight
            case (.arrive, .close200m): return .arriveSoon
            default: return nil
            }
        }
    }

    public static func closePhrase(_ reason: ZoneReason) -> PhraseID {
        switch reason {
        case .narrowView: .closeNarrowView
        case .laneChange: .closeLaneChange
        case .leftTurn: .closeLeftTurn
        case .parking: .closeParking
        case .custom: .closeCustom
        }
    }

    /// 1km·500m는 기본 음성, 200m는 운전자가 고른 음성.
    public static func voice(for stage: GuidanceStage, kind: GuidanceTargetKind, options: GuidanceOptions) -> VoiceChoice {
        guard stage == .close200m else { return .standard }
        switch kind {
        case let .zone(_, voice): return voice
        case .turn(.arrive): return .standard
        case .turn: return options.turnCloseVoice
        }
    }
}

/// 경로 진행에 따른 안내 계산. 화면·오디오에 의존하지 않는다.
///
/// 규칙
/// - 선택 경로를 따라 남은 거리로 판단한다. 경로에 없는 구간(우회한 구간)은 대상이 아니다.
/// - sessionId·대상·단계 조합마다 한 번만 낸다. 경계에서 위치가 흔들려도 반복하지 않는다.
/// - 여러 단계를 한 번에 넘으면 지난 단계는 생략하고 현재 가장 가까운 유효 단계만 낸다.
/// - 한 번에 하나만 낸다. 주의 구간 안내가 회전 안내보다 우선하고, 같은 종류끼리는 가까운 쪽이 먼저다.
public final class GuidanceEngine {
    public let sessionId: String
    public let targets: [GuidanceTarget]
    private var fired = Set<String>()

    public init(sessionId: String, targets: [GuidanceTarget]) {
        self.sessionId = sessionId
        self.targets = targets
    }

    public var firedKeys: Set<String> { fired }

    public func onProgress(_ progressMeters: Double, options: GuidanceOptions = GuidanceOptions(), offRoute: Bool = false) -> GuidanceCue? {
        if offRoute { return nil }
        var best: (GuidanceTarget, GuidanceStage, PhraseID, Double)?
        let nextTurn = nextTurnAlong(after: progressMeters)
        for t in targets {
            let remaining = t.alongMeters - progressMeters
            if remaining < 0 { continue }
            // 회전 안내는 바로 다음 회전만 대상으로 한다(앞 회전을 지나기 전에 뒤 회전을 말하지 않는다).
            if !t.kind.isZone, let nextTurn, t.alongMeters > nextTurn { continue }
            guard let stage = currentStage(remaining, kind: t.kind),
                  !fired.contains(cueKey(sessionId, t.id, stage)),
                  let phrase = GuidancePhrases.phrase(for: stage, kind: t.kind) else { continue }
            if let b = best {
                let better = (t.kind.isZone && !b.0.kind.isZone)
                    || (t.kind.isZone == b.0.kind.isZone && remaining < b.3)
                if !better { continue }
            }
            best = (t, stage, phrase, remaining)
        }
        guard let (target, stage, phrase, remaining) = best else { return nil }
        markFiredThrough(target.id, stage)
        return GuidanceCue(
            sessionId: sessionId, targetId: target.id, targetName: target.name, isZone: target.kind.isZone,
            stage: stage, phrase: phrase, voice: GuidancePhrases.voice(for: stage, kind: target.kind, options: options),
            remainingMeters: remaining
        )
    }

    /// 아직 지나지 않은 가장 가까운 회전 지점의 위치.
    private func nextTurnAlong(after progress: Double) -> Double? {
        targets.filter { !$0.kind.isZone && $0.alongMeters >= progress }.map(\.alongMeters).min()
    }

    /// 남은 거리에서 가장 가까운(문턱이 가장 작은) 유효 단계. 문구가 없는 단계는 건너뛴다.
    private func currentStage(_ remaining: Double, kind: GuidanceTargetKind) -> GuidanceStage? {
        GuidanceStage.allCases
            .filter { remaining <= $0.thresholdMeters && GuidancePhrases.phrase(for: $0, kind: kind) != nil }
            .min { $0.thresholdMeters < $1.thresholdMeters }
    }

    /// 이 단계와 그보다 먼 단계는 모두 지난 것으로 처리한다.
    private func markFiredThrough(_ targetId: String, _ stage: GuidanceStage) {
        for s in GuidanceStage.allCases where s.thresholdMeters >= stage.thresholdMeters {
            fired.insert(cueKey(sessionId, targetId, s))
        }
    }

    /// 시연 도구: 아직 나오지 않은 다음 안내 지점(문턱) 바로 앞의 진행 거리.
    public func nextCuePoint(after progressMeters: Double, lead: Double = 40, zonesOnly: Bool = false) -> Double? {
        var bestPoint: Double?
        // 안내가 모두 나온 회전은 건너뛰고, 아직 안내가 남은 가장 가까운 회전만 대상으로 한다.
        let nextTurn = targets
            .filter { t in !t.kind.isZone && t.alongMeters >= progressMeters &&
                GuidanceStage.allCases.contains { s in
                    GuidancePhrases.phrase(for: s, kind: t.kind) != nil && !fired.contains(cueKey(sessionId, t.id, s))
                } }
            .map(\.alongMeters).min()
        for t in targets where !zonesOnly || t.kind.isZone {
            if !t.kind.isZone, let nextTurn, t.alongMeters > nextTurn { continue }
            for s in GuidanceStage.allCases where GuidancePhrases.phrase(for: s, kind: t.kind) != nil {
                if fired.contains(cueKey(sessionId, t.id, s)) { continue }
                let p = t.alongMeters - s.thresholdMeters - lead
                if p > progressMeters, bestPoint == nil || p < bestPoint! { bestPoint = p }
            }
        }
        return bestPoint
    }

    /// 시연 도구(위치 도약 확인): 200m 안내가 남은 앞쪽 주의 구간까지 remaining m 남은 진행 거리.
    public func skipAheadPoint(after progressMeters: Double, remaining: Double = 150) -> Double? {
        targets
            .filter { $0.kind.isZone && !fired.contains(cueKey(sessionId, $0.id, .close200m)) }
            .map { $0.alongMeters - remaining }
            .filter { $0 > progressMeters }
            .min()
    }

    /// 선택 경로 위에 있고 안내가 켜진 구간, 그리고 경로의 회전 지점을 대상으로 만든다.
    public static func targets(route: [DiagramPoint], zones: [CautionZone], options: GuidanceOptions) -> [GuidanceTarget] {
        var out: [GuidanceTarget] = zones.compactMap { z in
            guard z.guidanceEnabled else { return nil }
            let proj = Geometry.project(route, z.point)
            guard proj.distanceMeters <= z.radiusMeters else { return nil }
            return GuidanceTarget(id: z.id, name: z.name, kind: .zone(reason: z.reason, voice: z.voiceChoice), alongMeters: proj.alongMeters)
        }
        if options.turnGuidanceEnabled {
            for (i, m) in Geometry.maneuvers(route).enumerated() where m.direction != .straight {
                let name = switch m.direction {
                case .left: "왼쪽 회전"
                case .right: "오른쪽 회전"
                default: "목적지"
                }
                out.append(GuidanceTarget(id: "turn-\(i)", name: name, kind: .turn(m.direction), alongMeters: m.alongMeters))
            }
        }
        return out
    }
}
