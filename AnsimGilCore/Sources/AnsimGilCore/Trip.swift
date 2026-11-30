import Foundation

/// 모의주행 상태 전이. idle → ready → running ↔ paused → arrived | cancelled.
/// 끝난 주행은 재개하지 않고 새 주행(새 sessionId)으로 만든다.
public enum TripStateMachine {
    private static let allowed: [TripState: Set<TripState>] = [
        .idle: [.ready],
        .ready: [.running, .cancelled, .ready],
        .running: [.paused, .arrived, .cancelled],
        .paused: [.running, .cancelled],
        .arrived: [.ready, .idle],
        .cancelled: [.ready, .idle],
    ]

    public static func canMove(_ from: TripState, _ to: TripState) -> Bool { allowed[from]?.contains(to) == true }
    public static func isActive(_ s: TripState) -> Bool { s == .running || s == .paused }
    public static func isFinished(_ s: TripState) -> Bool { s == .arrived || s == .cancelled }
}

/// 시나리오 시간과 경로 길이로 진행률을 계산한다. 남은 거리·도착 예정·화살표가 같은 값을 쓴다.
public enum SimulationMath {
    public static func progressMeters(elapsed: Double, total: Double, length: Double) -> Double {
        guard total > 0, length > 0 else { return 0 }
        return min(max(elapsed / total, 0), 1) * length
    }

    public static func elapsed(forProgress progress: Double, total: Double, length: Double) -> Double {
        guard length > 0 else { return 0 }
        return min(max(progress / length, 0), 1) * total
    }
}

/// 연속 운전 2시간 휴식 안내. 한 주행에서 한 번만 낸다.
public enum RestReminder {
    public static let continuousLimitSeconds: Double = 2 * 60 * 60

    public static func shouldNotify(previous: Double, current: Double, alreadyShown: Bool) -> Bool {
        !alreadyShown && previous < continuousLimitSeconds && current >= continuousLimitSeconds
    }
}
