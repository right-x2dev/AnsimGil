import AnsimGilCore
import Foundation

struct TripSnapshot {
    var sessionId: String?
    var state: TripState = .idle
    var plan: RoutePlan?
    var destinationName = ""
    var progressMeters = 0.0
    var elapsedSeconds = 0.0
    var speed = 10
    var lastCue: GuidanceCue?
    /// 마지막 안내 대상의 경로상 위치(m). 지나면 화면 안내를 내린다.
    var lastCueAlong: Double?
    var cueHistory: [GuidanceCue] = []
    var startedAt: Date?
    var savedRecordId: String?
    var zoneTargetCount = 0
    var turnTargetCount = 0
    var maneuvers: [Maneuver] = []
    /// 시연 도구로 더한 '이미 연속 운전한 시간'(초). 실제 운전 시간이 아니다.
    var continuousOffset = 0.0
    var restNoticeShown = false

    var continuousSeconds: Double { continuousOffset + elapsedSeconds }
    var length: Double { plan?.lengthMeters ?? 0 }
    var totalSeconds: Double { Double((plan?.minutes ?? 0) * 60) }
    var remainingMeters: Double { max(0, length - progressMeters) }
    var remainingSeconds: Double { max(0, totalSeconds - elapsedSeconds) }
    var nextManeuver: Maneuver? { Geometry.nextManeuver(maneuvers, progressMeters: progressMeters) }
}

/// 모의주행의 원본 상태. 화면과 무관하게 앱에 하나만 있다.
/// 모의주행 기록은 simulation 출처로만 저장하고 실제 운전으로 표시하지 않는다.
@MainActor
final class TripController: ObservableObject {
    @Published private(set) var snap = TripSnapshot()

    private let model: AppModel
    private let audio: AudioService
    private var engine: GuidanceEngine?
    private var ticker: Task<Void, Never>?
    private var preparedZones: [CautionZone] = []

    init(model: AppModel, audio: AudioService) {
        self.model = model
        self.audio = audio
        audio.onInterrupted = { [weak self] in self?.pause() }
    }

    func prepare(plan: RoutePlan, zones: [CautionZone], destinationName: String) {
        stopTicker()
        audio.stopAll()
        audio.resetHistory()
        let sessionId = UUID().uuidString
        preparedZones = zones
        let targets = GuidanceEngine.targets(route: plan.candidate.points, zones: zones, options: model.data.settings.guidance)
        engine = GuidanceEngine(sessionId: sessionId, targets: targets)
        snap = TripSnapshot(
            sessionId: sessionId, state: .ready, plan: plan, destinationName: destinationName,
            speed: model.data.settings.speed,
            zoneTargetCount: targets.filter(\.kind.isZone).count,
            turnTargetCount: targets.filter { !$0.kind.isZone }.count,
            maneuvers: Geometry.maneuvers(plan.candidate.points)
        )
    }

    func start() {
        guard snap.state == .ready else { return }
        snap.state = .running
        snap.startedAt = Date()
        audio.play(VoiceRequest(key: "start-\(snap.sessionId ?? "")", phrase: .tripStart, choice: .standard, priority: AudioService.priorityGeneral))
        startTicker()
    }

    func pause() {
        guard snap.state == .running else { return }
        stopTicker()
        audio.stopAll()
        snap.state = .paused
    }

    func resume() {
        guard snap.state == .paused else { return }
        snap.state = .running
        startTicker()
    }

    /// 주행 종료(중단). 시작한 주행이면 기록을 한 번 저장한다.
    func cancel() {
        guard TripStateMachine.canMove(snap.state, .cancelled) else { return }
        stopTicker()
        audio.stopAll()
        let started = snap.startedAt != nil
        snap.state = .cancelled
        if started { saveRecord(.cancelled) }
    }

    /// 같은 경로로 새 주행을 만든다. 진행률·발화 이력·대기 음성을 모두 초기화한다.
    func restart() {
        guard let plan = snap.plan else { return }
        if TripStateMachine.isActive(snap.state) { cancel() }
        prepare(plan: plan, zones: preparedZones, destinationName: snap.destinationName)
        start()
    }

    func clear() {
        stopTicker()
        audio.stopAll()
        engine = nil
        snap = TripSnapshot()
    }

    /// 앱이 화면에서 사라지면 일시정지한다. 복귀 후 사용자가 직접 다시 출발한다.
    func onAppBackground() { if snap.state == .running { pause() } }

    // MARK: 시연 도구

    func jumpToNextCue() -> Bool {
        guard let e = engine, TripStateMachine.isActive(snap.state),
              let target = e.nextCuePoint(after: snap.progressMeters) else { return false }
        move(to: target)
        return true
    }

    func skipAheadPastCues() -> Bool {
        guard let e = engine, TripStateMachine.isActive(snap.state),
              let target = e.skipAheadPoint(after: snap.progressMeters) else { return false }
        move(to: target)
        return true
    }

    func simulateNearTwoHours() -> Bool {
        guard TripStateMachine.isActive(snap.state), !snap.restNoticeShown else { return false }
        snap.continuousOffset = max(0, RestReminder.continuousLimitSeconds - 10 - snap.elapsedSeconds)
        return true
    }

    /// 자동 시연용: 진행 위치를 옮긴다(지난 안내는 엔진 규칙대로 생략된다).
    func seek(to progress: Double) {
        guard TripStateMachine.isActive(snap.state) else { return }
        move(to: progress)
    }

    private func move(to progress: Double) {
        audio.stopAll()
        snap.progressMeters = progress
        snap.elapsedSeconds = SimulationMath.elapsed(forProgress: progress, total: snap.totalSeconds, length: snap.length)
    }

    // MARK: 진행

    private func startTicker() {
        stopTicker()
        ticker = Task { [weak self] in
            var last = Date()
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 100_000_000)
                guard let self, self.snap.state == .running else { return }
                let now = Date()
                self.tick(now.timeIntervalSince(last))
                last = now
            }
        }
    }

    private func stopTicker() {
        ticker?.cancel()
        ticker = nil
    }

    private func tick(_ dtReal: Double) {
        guard snap.state == .running, let e = engine else { return }
        // 기기 지연으로 한 틱이 길어도 위치가 크게 도약하지 않게 제한한다.
        let dt = min(max(dtReal, 0), 0.5)
        var next = snap
        next.elapsedSeconds = min(snap.elapsedSeconds + dt * Double(snap.speed), snap.totalSeconds)
        next.progressMeters = SimulationMath.progressMeters(elapsed: next.elapsedSeconds, total: snap.totalSeconds, length: snap.length)
        let sessionId = snap.sessionId
        let valid: () -> Bool = { [weak self] in self?.snap.sessionId == sessionId && self?.snap.state == .running }

        if RestReminder.shouldNotify(previous: snap.continuousSeconds, current: next.continuousSeconds, alreadyShown: snap.restNoticeShown) {
            next.restNoticeShown = true
            audio.play(VoiceRequest(key: "rest-\(sessionId ?? "")", phrase: .restReminder, choice: .standard,
                                    priority: AudioService.priorityGeneral, stillValid: valid))
        }
        if let cue = e.onProgress(next.progressMeters, options: model.data.settings.guidance) {
            next.lastCue = cue
            next.lastCueAlong = next.progressMeters + cue.remainingMeters
            next.cueHistory.append(cue)
            let familyId = cue.isZone
                ? preparedZones.first { $0.id == cue.targetId }?.familyVoiceId
                : model.data.settings.turnFamilyVoiceId
            audio.play(VoiceRequest(key: cue.key, phrase: cue.phrase, choice: cue.voice,
                                    priority: cue.isZone ? AudioService.priorityCaution : AudioService.priorityTurn,
                                    familyVoiceId: familyId, stillValid: valid))
        }
        if next.progressMeters >= snap.length - 0.01 {
            next.progressMeters = snap.length
            next.state = .arrived
            snap = next
            stopTicker()
            audio.stopAll()
            audio.play(VoiceRequest(key: "arrive-\(sessionId ?? "")", phrase: .arrived, choice: .standard, priority: AudioService.priorityCaution))
            saveRecord(.arrived)
        } else {
            snap = next
        }
    }

    private func saveRecord(_ status: TripEndStatus) {
        guard let plan = snap.plan, let sessionId = snap.sessionId, let started = snap.startedAt else { return }
        let names = Dictionary(uniqueKeysWithValues: preparedZones.map { ($0.id, $0.name) })
        let record = TripRecord(
            id: sessionId, routeKind: plan.kind, routeId: plan.candidate.id, destinationName: snap.destinationName,
            distanceMeters: snap.progressMeters, scenarioSeconds: Int(snap.elapsedSeconds), startedAt: started, endedAt: Date(),
            status: status, origin: .simulation,
            avoidedZoneNames: plan.avoidedZoneIds.compactMap { names[$0] },
            passedZoneNames: plan.passedZoneIds.compactMap { names[$0] },
            cueCount: snap.cueHistory.filter(\.isZone).count
        )
        if model.saveTripOnce(record) { snap.savedRecordId = sessionId }
    }
}
