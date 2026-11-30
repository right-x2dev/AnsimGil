import Foundation

// 실제 운전습관 측정(노션 2번 1항). 위치(GPS) 속도 변화로만 판단한다.
// 차선 이탈·페달 오조작·사고는 이 자료로 확정하지 않고, 제한속도 자료가 없어 과속도 판정하지 않는다.

/// 위치 한 점. speed < 0 이면 속도를 모르는 자료다.
public struct LocationSample: Sendable, Hashable {
    public var time: Date
    public var latitude: Double
    public var longitude: Double
    /// m/s
    public var speed: Double
    /// m. 음수면 위치가 유효하지 않다.
    public var horizontalAccuracy: Double

    public init(time: Date, latitude: Double, longitude: Double, speed: Double, horizontalAccuracy: Double) {
        self.time = time; self.latitude = latitude; self.longitude = longitude
        self.speed = speed; self.horizontalAccuracy = horizontalAccuracy
    }
}

public enum DrivingEventKind: String, Codable, Sendable, CaseIterable {
    case hardAccel, hardBrake
    public var label: String {
        switch self {
        case .hardAccel: "급가속"
        case .hardBrake: "급감속"
        }
    }
}

public struct DrivingEvent: Codable, Hashable, Sendable {
    public var kind: DrivingEventKind
    public var time: Date
    public var latitude: Double
    public var longitude: Double
    /// 측정한 가속도(m/s²).
    public var value: Double
}

/// 한 번의 실제 주행 기록. 원시 위치 자료는 저장하지 않고 요약만 남긴다.
public struct MeasuredTrip: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var start: Date
    public var end: Date
    public var distanceMeters: Double
    public var nightDistanceMeters: Double
    public var events: [DrivingEvent]
    /// 위치 자료가 끊긴 횟수(앱이 꺼졌거나 신호가 약했던 때).
    public var gapCount: Int
    /// 움직이는 동안 이 앱 화면을 누른 횟수(다른 앱 사용은 알 수 없다).
    public var interactionsWhileMoving: Int
    /// 직접 운전했는지 운전자에게 확인한 결과. nil이면 아직 묻지 않았다.
    public var driverConfirmed: Bool?
    /// measured(실제) 또는 fixture(시험용 샘플 재생).
    public var origin: DataOrigin

    public var duration: TimeInterval { end.timeIntervalSince(start) }
    public func count(_ kind: DrivingEventKind) -> Int { events.filter { $0.kind == kind }.count }
    /// 점수·비교에 쓰는 기록: 실제 측정이고 운전자가 직접 운전했다고 확인한 것만.
    public var countsAsDriving: Bool { origin == .measured && driverConfirmed == true }
}

public struct MeasurementConfig: Sendable {
    public var startSpeed = 10.0 / 3.6
    public var startHold: TimeInterval = 15
    public var endSpeed = 3.0 / 3.6
    public var endHold: TimeInterval = 180
    public var maxAccuracy = 30.0
    /// 이보다 길게 자료가 끊기면 거리·가속도를 이어서 계산하지 않는다.
    public var maxGap: TimeInterval = 10
    /// 자료가 이만큼 끊기면 주행이 끝난 것으로 본다.
    public var endOnGap: TimeInterval = 600
    public var accelThreshold = 2.5
    public var brakeThreshold = -3.0
    public var sustain: TimeInterval = 1
    public var eventCooldown: TimeInterval = 5
    /// 차로 낼 수 없는 위치 도약(m/s)은 거리에서 뺀다.
    public var maxPlausibleSpeed = 70.0
    public init() {}
}

/// 위치 자료를 받아 주행 시작·끝과 급가속·급감속을 찾는다. 화면·센서에 의존하지 않는다.
public final class DrivingRecorder {
    public enum Output: Equatable {
        case tripStarted(Date)
        case tripEnded(MeasuredTrip)
    }

    public struct Live: Equatable, Sendable {
        public var start: Date
        public var distanceMeters: Double
        public var hardAccel: Int
        public var hardBrake: Int
        public var speed: Double
    }

    public let config: MeasurementConfig
    public let origin: DataOrigin
    public private(set) var live: Live?

    private var aboveSince: Date?
    private var pending: [LocationSample] = []
    private var belowSince: Date?
    private var prev: LocationSample?
    private var lastValidTime: Date?
    private var accelRun: Date?
    private var brakeRun: Date?
    private var lastEvent: Date?
    // 현재 주행 누적
    private var distance = 0.0
    private var night = 0.0
    private var events: [DrivingEvent] = []
    private var gaps = 0
    private var interactions = 0
    private var nightCache: [String: (rise: Date, set: Date)] = [:]

    public init(config: MeasurementConfig = MeasurementConfig(), origin: DataOrigin = .measured) {
        self.config = config
        self.origin = origin
    }

    public var isDriving: Bool { live != nil }

    /// 운전 중 이 앱 화면을 누른 경우 알린다. 움직이는 중일 때만 센다.
    public func noteInteraction() {
        if let l = live, l.speed >= config.startSpeed { interactions += 1 }
    }

    public func ingest(_ s: LocationSample) -> [Output] {
        var out: [Output] = []
        // 오래 끊겼다가 다시 들어오면 진행 중 주행은 마지막 자료 시각에 끝낸다.
        if let lastValid = lastValidTime, s.time.timeIntervalSince(lastValid) > config.endOnGap {
            if let t = finish(at: lastValid) { out.append(.tripEnded(t)) }
            resetIdle()
        }
        guard s.horizontalAccuracy >= 0, s.horizontalAccuracy <= config.maxAccuracy, s.speed >= 0 else { return out }
        defer { lastValidTime = s.time }

        if live == nil {
            if s.speed >= config.startSpeed {
                if aboveSince == nil { aboveSince = s.time; pending = [] }
                pending.append(s)
                if let since = aboveSince, s.time.timeIntervalSince(since) >= config.startHold {
                    beginTrip(at: since)
                    out.append(.tripStarted(since))
                    let buffered = pending
                    pending = []
                    prev = nil
                    for b in buffered { integrate(b) }
                }
            } else {
                aboveSince = nil
                pending = []
            }
            return out
        }

        integrate(s)
        if s.speed < config.endSpeed {
            if belowSince == nil { belowSince = s.time }
            if let since = belowSince, s.time.timeIntervalSince(since) >= config.endHold {
                if let t = finish(at: since) { out.append(.tripEnded(t)) }
                resetIdle()
            }
        } else {
            belowSince = nil
        }
        return out
    }

    /// 위치가 들어오지 않아도 시간이 흐른 것으로 끝을 판단한다(멈춰 있으면 위치가 드물게 온다).
    /// 느린 상태로 3분, 또는 마지막 자료 뒤 3분 동안 새 자료가 없으면 주행을 끝낸다.
    public func tick(now: Date) -> MeasuredTrip? {
        guard live != nil else { return nil }
        if let since = belowSince, now.timeIntervalSince(since) >= config.endHold {
            let t = finish(at: since)
            resetIdle()
            return t
        }
        if let last = lastValidTime, now.timeIntervalSince(last) >= config.endHold {
            let t = finish(at: last)
            resetIdle()
            return t
        }
        return nil
    }

    /// 측정을 끄거나 앱이 종료될 때 진행 중 주행을 마무리한다.
    public func flush(at time: Date) -> MeasuredTrip? {
        let end = min(time, lastValidTime ?? time)
        let t = finish(at: end)
        resetIdle()
        return t
    }

    private func beginTrip(at time: Date) {
        live = Live(start: time, distanceMeters: 0, hardAccel: 0, hardBrake: 0, speed: 0)
        distance = 0; night = 0; events = []; gaps = 0; interactions = 0
        accelRun = nil; brakeRun = nil; lastEvent = nil; belowSince = nil
    }

    private func integrate(_ s: LocationSample) {
        defer {
            prev = s
            live?.speed = s.speed
            live?.distanceMeters = distance
            live?.hardAccel = events.filter { $0.kind == .hardAccel }.count
            live?.hardBrake = events.filter { $0.kind == .hardBrake }.count
        }
        guard let p = prev else { return }
        let dt = s.time.timeIntervalSince(p.time)
        guard dt > 0 else { return }
        if dt > config.maxGap {
            gaps += 1
            accelRun = nil; brakeRun = nil
            return
        }
        let d = Self.haversine(p.latitude, p.longitude, s.latitude, s.longitude)
        if d / dt <= config.maxPlausibleSpeed {
            distance += d
            let mid = p.time.addingTimeInterval(dt / 2)
            if isNight(mid, lat: (p.latitude + s.latitude) / 2, lon: (p.longitude + s.longitude) / 2) { night += d }
        }
        guard dt >= 0.2 else { return }
        let a = (s.speed - p.speed) / dt
        accelRun = a >= config.accelThreshold ? (accelRun ?? p.time) : nil
        brakeRun = a <= config.brakeThreshold ? (brakeRun ?? p.time) : nil
        let cooled = lastEvent.map { s.time.timeIntervalSince($0) >= config.eventCooldown } ?? true
        if cooled, let r = accelRun, s.time.timeIntervalSince(r) >= config.sustain {
            events.append(DrivingEvent(kind: .hardAccel, time: s.time, latitude: s.latitude, longitude: s.longitude, value: a))
            lastEvent = s.time; accelRun = nil
        } else if cooled, let r = brakeRun, s.time.timeIntervalSince(r) >= config.sustain {
            events.append(DrivingEvent(kind: .hardBrake, time: s.time, latitude: s.latitude, longitude: s.longitude, value: a))
            lastEvent = s.time; brakeRun = nil
        }
    }

    private func finish(at end: Date) -> MeasuredTrip? {
        guard let l = live else { return nil }
        let trip = MeasuredTrip(id: UUID().uuidString, start: l.start, end: max(end, l.start), distanceMeters: distance,
                                nightDistanceMeters: night, events: events, gapCount: gaps,
                                interactionsWhileMoving: interactions, driverConfirmed: nil, origin: origin)
        live = nil
        return trip
    }

    private func resetIdle() {
        live = nil; aboveSince = nil; pending = []; belowSince = nil; prev = nil
        accelRun = nil; brakeRun = nil
    }

    private func isNight(_ t: Date, lat: Double, lon: Double) -> Bool {
        let cal = AppTime.calendar
        let c = cal.dateComponents([.year, .month, .day], from: t)
        let key = "\(c.year!)-\(c.month!)-\(c.day!)-\(Int(lat))-\(Int(lon))"
        if nightCache[key] == nil {
            let loc = SunCalculator.Location(latitude: lat, longitude: lon, name: "")
            if let r = SunCalculator.sunrise(on: t, at: loc), let st = SunCalculator.sunset(on: t, at: loc) {
                nightCache[key] = (r, st)
            }
        }
        guard let n = nightCache[key] else { return false }
        return t < n.rise || t > n.set
    }

    public static func haversine(_ lat1: Double, _ lon1: Double, _ lat2: Double, _ lon2: Double) -> Double {
        let r = 6_371_000.0, rad = Double.pi / 180
        let dLat = (lat2 - lat1) * rad, dLon = (lon2 - lon1) * rad
        let a = sin(dLat / 2) * sin(dLat / 2) + cos(lat1 * rad) * cos(lat2 * rad) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * asin(min(1, sqrt(a)))
    }
}

/// 시험·시연용 샘플 주행. 실제 도로를 뜻하지 않으며 기록은 fixture 출처로 남긴다.
public enum SampleDrive {
    /// 1초 간격: 천천히 출발 → 정속 → 급가속 1번 → 정속 → 급감속 1번 → 정속 → 멈춘 뒤 3분 넘게 정차.
    public static func samples(start: Date, latitude: Double = 37.5665, longitude: Double = 126.9780) -> [LocationSample] {
        var speeds: [Double] = []
        for i in 0..<20 { speeds.append(Double(i) * 0.7) }          // 0 → 13.3 m/s, 0.7 m/s²
        speeds += Array(repeating: 13.9, count: 60)
        speeds += [13.9, 16.9, 17.0]                                   // +3.0 m/s² (급가속)
        speeds += Array(repeating: 17.0, count: 40)
        speeds += [17.0, 13.0, 12.9]                                   // −4.0 m/s² (급감속)
        speeds += Array(repeating: 12.9, count: 40)
        for i in 1...13 { speeds.append(max(0, 12.9 - Double(i))) }    // 천천히 정지
        speeds += Array(repeating: 0, count: 200)
        var lat = latitude
        var out: [LocationSample] = []
        for (i, v) in speeds.enumerated() {
            lat += v / 111_320
            out.append(LocationSample(time: start.addingTimeInterval(Double(i)), latitude: lat, longitude: longitude, speed: v, horizontalAccuracy: 5))
        }
        return out
    }
}

/// 실제 기록 집계. 직접 운전했다고 확인한 실제 측정 기록만 쓴다.
public enum MeasuredStats {
    public static func period(_ trips: [MeasuredTrip], label: String, from: Date, to: Date) -> PeriodStats {
        let ts = trips.filter { $0.countsAsDriving && $0.start >= from && $0.start < to }
        return PeriodStats(label: label, start: from, end: to.addingTimeInterval(-1),
                           distanceKm: ts.reduce(0) { $0 + $1.distanceMeters } / 1000,
                           hardAccelCount: ts.reduce(0) { $0 + $1.count(.hardAccel) },
                           hardBrakeCount: ts.reduce(0) { $0 + $1.count(.hardBrake) },
                           nightDistanceKm: ts.reduce(0) { $0 + $1.nightDistanceMeters } / 1000,
                           origin: .measured)
    }

    public enum BaselineState {
        /// 실제 기록이 없음.
        case none
        /// 첫 기록일부터 30일 기준선을 모으는 중.
        case collecting(day: Int, baseline: PeriodStats)
        /// 기준선과 최근 30일 비교.
        case compared(BaselineComparison)
    }

    /// 첫 실제 기록일부터 30일이 기준선. 그 뒤 최근 30일(기준선과 겹치지 않게)과 비교한다.
    public static func baseline(_ trips: [MeasuredTrip], now: Date) -> BaselineState {
        let driving = trips.filter(\.countsAsDriving)
        guard let first = driving.map(\.start).min() else { return .none }
        let cal = AppTime.calendar
        let day0 = cal.startOfDay(for: first)
        let baseEnd = cal.date(byAdding: .day, value: BaselineCalculator.baselineDays, to: day0)!
        let base = period(driving, label: "기준선 30일", from: day0, to: baseEnd)
        if now < baseEnd {
            let day = (cal.dateComponents([.day], from: day0, to: now).day ?? 0) + 1
            return .collecting(day: day, baseline: base)
        }
        let recentStart = max(baseEnd, cal.date(byAdding: .day, value: -BaselineCalculator.baselineDays, to: now)!)
        let recent = period(driving, label: "최근 30일", from: recentStart, to: now)
        return .compared(BaselineCalculator.compare(previous: base, recent: recent)!)
    }
}
