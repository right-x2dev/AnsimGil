import AnsimGilCore
import Foundation

/// 자동 시연: 발표 영상용으로 앱이 스스로 화면을 넘기며 약 1분 동안 핵심 장면을 보여준다.
/// 장면 A(구간 등록 → 우회 → 회전 상황 안내 → 도착·공유) → 장면 B(기존 경로 → 가족 목소리 안내).
/// 앱을 `-autoDemo` 인자로 실행하거나, 설정의 '자동 시연'으로 시작한다.
@MainActor
final class DemoDirector: ObservableObject {
    @Published private(set) var running = false

    private let model: AppModel
    private let trip: TripController
    private let audio: AudioService

    init(model: AppModel, trip: TripController, audio: AudioService) {
        self.model = model
        self.trip = trip
        self.audio = audio
    }

    static var requestedAtLaunch: Bool { ProcessInfo.processInfo.arguments.contains("-autoDemo") }

    func run(startDelay: Double = 1.5) async {
        guard !running else { return }
        running = true
        defer {
            running = false
            model.setSpeed(10)
            model.demoPrefillZone = false
            model.demoShare = false
        }

        // 준비: 처음 상태, 10배속, 홈 화면
        trip.clear()
        model.showDrive = false
        model.resetDemo()
        model.setSpeed(10)
        model.morePath = []
        model.tab = .home
        await wait(startDelay + 2.0)

        // 장면 A ─ 병원 → 경로 비교(구간 없음) → 구간 등록
        model.chooseDestination(DemoScenario.hospital)
        model.homePath = [.compare]
        await wait(2.2)
        model.demoPrefillZone = true
        model.homePath.append(.zoneEdit(nil))
        await wait(3.0)
        let family = model.data.voiceProfiles.first
        let zone = CautionZone(name: DemoScenario.j01Name, point: DemoScenario.j01Point, reason: .narrowView,
                               voiceChoice: family == nil ? .standard : .family, familyVoiceId: family?.id)
        model.saveZone(zone)
        model.demoPrefillZone = false
        model.homePath = [.compare]
        await wait(3.5)

        // 우회 경로로 출발
        guard let cmp = model.comparison, case let .found(detour, _, _) = cmp.avoidance else { return }
        model.chosenPlan = detour
        trip.prepare(plan: detour, zones: model.data.zones, destinationName: model.destinationName)
        model.showDrive = true
        await wait(1.8)
        trip.start()
        await wait(2.2)
        // 첫 왼쪽 회전 조금 전으로 이동 → 예고·차로·상황 안내, 이어서 오른쪽 회전 안내까지 그대로 진행
        trip.seek(to: 2380)
        await waitUntil(timeout: 40) { self.trip.snap.cueHistory.contains { $0.phrase == .turnCloseRight } }
        await waitSilence()
        await wait(0.8)
        // 도착 직전으로 이동 → 도착 화면과 공유 미리보기
        model.demoShare = true
        trip.seek(to: 9380)
        await waitUntil(timeout: 10) { self.trip.snap.state == .arrived }
        await wait(8.0)

        // 장면 B ─ 기존 경로 + 가족 목소리
        trip.clear()
        model.showDrive = false
        model.demoShare = false
        model.homePath = []
        await wait(1.5)
        model.chooseDestination(DemoScenario.hospital)
        model.homePath = [.compare]
        await wait(2.5)
        guard let cmp2 = model.comparison else { return }
        // 가족 목소리 카드가 충분히 보이도록 장면 B는 5배속
        model.setSpeed(5)
        model.chosenPlan = cmp2.baseline
        trip.prepare(plan: cmp2.baseline, zones: model.data.zones, destinationName: model.destinationName)
        model.showDrive = true
        await wait(1.8)
        trip.start()
        await wait(2.2)
        trip.seek(to: 5600)
        await waitUntil(timeout: 30) { self.trip.snap.cueHistory.contains { $0.isZone && $0.stage == .close200m } }
        await wait(0.5)
        await waitSilence()
        await wait(1.2)
        trip.seek(to: 8130)
        await waitUntil(timeout: 10) { self.trip.snap.state == .arrived }
        await wait(3.5)

        // 마무리: 홈으로
        trip.clear()
        model.showDrive = false
        model.homePath = []
    }

    private func wait(_ s: Double) async {
        try? await Task.sleep(nanoseconds: UInt64(s * 1_000_000_000))
    }

    private func waitUntil(timeout: Double, _ cond: @escaping () -> Bool) async {
        let end = Date().addingTimeInterval(timeout)
        while !cond() && Date() < end { await wait(0.1) }
    }

    /// 지금 나오는 안내 음성이 끝날 때까지 기다린다(최대 12초).
    private func waitSilence() async {
        await waitUntil(timeout: 12) { self.audio.speaking == nil }
    }
}
