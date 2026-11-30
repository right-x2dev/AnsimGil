import XCTest
@testable import AnsimGilCore

private func j01(avoid: Bool = true, guide: Bool = true, voice: VoiceChoice = .standard) -> CautionZone {
    CautionZone(id: "J01", name: DemoScenario.j01Name, point: DemoScenario.j01Point, reason: .narrowView,
                avoidEnabled: avoid, guidanceEnabled: guide, voiceChoice: voice)
}

final class RouteTests: XCTestCase {
    // T04·T05
    func testFixtureNumbers() {
        XCTAssertEqual(Geometry.length(DemoScenario.r01.points), 8200, accuracy: 0.001)
        XCTAssertEqual(Geometry.length(DemoScenario.r02.points), 9500, accuracy: 0.001)
        XCTAssertTrue(Geometry.passesZone(DemoScenario.r01.points, center: DemoScenario.j01Point, radiusMeters: 100))
        XCTAssertFalse(Geometry.passesZone(DemoScenario.r02.points, center: DemoScenario.j01Point, radiusMeters: 100))
    }

    func testCompareFindsDetourWithExtraTimeComputed() throws {
        let c = try XCTUnwrap(RouteComparator.compare([DemoScenario.r02, DemoScenario.r01], zones: [j01()]))
        XCTAssertEqual(c.baseline.candidate.id, "R01")
        guard case let .found(plan, extra, extraMeters) = c.avoidance else { return XCTFail("우회 경로가 있어야 함") }
        XCTAssertEqual(plan.candidate.id, "R02")
        XCTAssertEqual(extra, 6)
        XCTAssertEqual(extraMeters, 1300, accuracy: 0.001)
        XCTAssertEqual(plan.avoidedZoneIds, ["J01"])
    }

    func testNoZonesMeansNotNeeded() throws {
        let c = try XCTUnwrap(RouteComparator.compare([DemoScenario.r01, DemoScenario.r02], zones: []))
        guard case .notNeeded = c.avoidance else { return XCTFail() }
    }

    func testAvoidOffMeansNotNeeded() throws {
        let c = try XCTUnwrap(RouteComparator.compare([DemoScenario.r01, DemoScenario.r02], zones: [j01(avoid: false)]))
        guard case .notNeeded = c.avoidance else { return XCTFail() }
        XCTAssertEqual(c.baseline.passedZoneIds, ["J01"])
    }

    /// 모든 우회 대상 구간을 피하지 못하면 '찾지 못함'이다.
    func testDetourMustAvoidAllTargets() throws {
        let onBoth = CautionZone(id: "Z2", name: "공통 구간", point: DiagramPoint(1500, 0), reason: .laneChange)
        let c = try XCTUnwrap(RouteComparator.compare([DemoScenario.r01, DemoScenario.r02], zones: [j01(), onBoth]))
        guard case .notFound = c.avoidance else { return XCTFail("공통 구간은 피할 수 없음") }
        XCTAssertEqual(Set(c.zonesToAvoid.map(\.id)), ["J01", "Z2"])
    }

    func testManeuversOnDetour() {
        let m = Geometry.maneuvers(DemoScenario.r02.points)
        XCTAssertEqual(m.map(\.direction), [.left, .right, .right, .left, .arrive])
        XCTAssertEqual(m.map(\.alongMeters), [3000, 3650, 8050, 8700, 9500])
        XCTAssertEqual(Geometry.maneuvers(DemoScenario.r01.points).map(\.direction), [.arrive])
    }

    func testSnapToRoads() throws {
        let s = try XCTUnwrap(Geometry.snapToRoads(DemoScenario.roadPolylines, DiagramPoint(6000, 200)))
        XCTAssertEqual(s.point, DiagramPoint(6000, 0))
    }

    func testZoneValidation() {
        XCTAssertEqual(validateZoneDraft(name: " ", point: nil, reason: .custom, customReason: "", memo: "").count, 3)
        XCTAssertTrue(validateZoneDraft(name: "병원 앞", point: DiagramPoint(0, 0), reason: .narrowView, customReason: "", memo: "").isEmpty)
        XCTAssertNotNil(validateZoneDraft(name: String(repeating: "가", count: 31), point: DiagramPoint(0, 0), reason: .parking, customReason: "", memo: "")[.name])
    }
}

final class GuidanceTests: XCTestCase {
    private func run(_ engine: GuidanceEngine, length: Double, step: Double = 10, options: GuidanceOptions = .init()) -> [GuidanceCue] {
        var out: [GuidanceCue] = []
        var p = 0.0
        while p <= length {
            if let c = engine.onProgress(p, options: options) { out.append(c) }
            p += step
        }
        return out
    }

    // T07: 기존 경로에서 1km·500m·200m가 한 번씩
    func testBaselineZoneCuesOnce() {
        let route = DemoScenario.r01.points
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: route, zones: [j01(voice: .family)], options: .init()))
        let cues = run(e, length: 8200).filter(\.isZone)
        XCTAssertEqual(cues.map(\.stage), [.notice1km, .near500m, .close200m])
        XCTAssertEqual(cues.map(\.phrase), [.cautionNotice1km, .cautionNearIntersection, .closeNarrowView])
        XCTAssertEqual(cues.map(\.voice), [.standard, .standard, .family])
    }

    // T06: 우회 경로에서는 J01 안내가 없음
    func testDetourHasNoZoneCue() {
        let route = DemoScenario.r02.points
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: route, zones: [j01()], options: .init()))
        XCTAssertTrue(run(e, length: 9500).filter(\.isZone).isEmpty)
    }

    // 노션 보완: 회전 지점마다 예고 → 차로 안내 → 상황 인지 안내
    func testDetourTurnCuesIncludeSituationAwareness() {
        let route = DemoScenario.r02.points
        let options = GuidanceOptions(turnGuidanceEnabled: true, turnCloseVoice: .family)
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: route, zones: [], options: options))
        let cues = run(e, length: 9500, options: options)
        let closes = cues.filter { $0.stage == .close200m }.map(\.phrase)
        XCTAssertEqual(closes, [.turnCloseLeft, .turnCloseRight, .turnCloseRight, .turnCloseLeft, .arriveSoon])
        XCTAssertTrue(cues.contains { $0.phrase == .turnLaneRight })
        XCTAssertTrue(cues.contains { $0.phrase == .turnLaneLeft })
        // 각 대상·단계는 한 번만
        XCTAssertEqual(Set(cues.map(\.key)).count, cues.count)
        // 회전 직전 음성은 설정을 따르고, 도착 안내는 기본 음성
        XCTAssertEqual(cues.first { $0.phrase == .turnCloseRight }?.voice, .family)
        XCTAssertEqual(cues.first { $0.phrase == .arriveSoon }?.voice, .standard)
        XCTAssertTrue(closes.allSatisfy { $0.recordable || $0 == .arriveSoon })
    }

    /// 시뮬레이터에서 발견: 왼쪽 회전 전에 다음 오른쪽 회전 예고가 먼저 나왔다. 바로 다음 회전만 안내해야 한다.
    func testOnlyNextTurnIsAnnounced() {
        let route = DemoScenario.r02.points
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: route, zones: [], options: .init()))
        var p = 0.0
        while p <= 9500 {
            if let c = e.onProgress(p) {
                let upcoming = Geometry.maneuvers(route).first { $0.alongMeters >= p }!
                XCTAssertEqual(c.targetId, "turn-\(Geometry.maneuvers(route).firstIndex(of: upcoming)!)", "진행 \(p)m에서 \(c.phrase)")
            }
            p += 10
        }
        // 시연 도구도 다음 회전의 안내 지점으로만 이동한다.
        let e2 = GuidanceEngine(sessionId: "t", targets: GuidanceEngine.targets(route: route, zones: [], options: .init()))
        _ = e2.onProgress(2000); _ = e2.onProgress(2500)
        XCTAssertEqual(e2.nextCuePoint(after: 2500) ?? 0, 3000 - 200 - 40, accuracy: 0.001)
    }

    /// 시뮬레이터에서 발견: 한 회전의 안내가 모두 나온 뒤 회전 지점에 닿기 전이면 '남은 안내 없음'이 됐다.
    func testJumpToolReachesEveryTurnCue() {
        let route = DemoScenario.r02.points
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: route, zones: [], options: .init()))
        var p = 0.0, cues: [GuidanceCue] = []
        while let next = e.nextCuePoint(after: p) {
            p = next
            // 안내 지점까지 조금씩 진행
            for step in stride(from: p, through: p + 60, by: 10) { if let c = e.onProgress(step) { cues.append(c) } }
            p += 60
        }
        XCTAssertEqual(cues.filter { $0.stage == .close200m }.count, 5)
    }

    func testTurnGuidanceCanBeTurnedOff() {
        let targets = GuidanceEngine.targets(route: DemoScenario.r02.points, zones: [], options: GuidanceOptions(turnGuidanceEnabled: false))
        XCTAssertTrue(targets.isEmpty)
    }

    // T08: 위치 도약 시 지난 안내를 몰아서 내지 않음
    func testJumpSkipsPassedStages() {
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: DemoScenario.r01.points, zones: [j01()], options: .init()))
        XCTAssertNil(e.onProgress(1000))
        let cue = e.onProgress(5850)
        XCTAssertEqual(cue?.stage, .close200m)
        XCTAssertNil(e.onProgress(5860))
        XCTAssertNil(e.onProgress(5900))
    }

    func testJitterDoesNotRepeat() {
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: DemoScenario.r01.points, zones: [j01()], options: .init()))
        XCTAssertNotNil(e.onProgress(5001))
        XCTAssertNil(e.onProgress(4999))
        XCTAssertNil(e.onProgress(5001))
    }

    func testZoneBeatsTurnWhenBothDue() {
        let zone = CautionZone(id: "Z", name: "회전 앞 구간", point: DiagramPoint(3000, 400), reason: .laneChange)
        let route = DemoScenario.r02.points
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: route, zones: [zone], options: .init()))
        // 3400(구간)까지 450m, 3650(회전)까지 700m: 둘 다 1km·500m 단계 안 → 구간 먼저
        let first = e.onProgress(2950)
        XCTAssertEqual(first?.targetId, "Z")
    }

    func testNextCuePoint() throws {
        let e = GuidanceEngine(sessionId: "s", targets: GuidanceEngine.targets(route: DemoScenario.r01.points, zones: [j01()], options: .init()))
        let p = try XCTUnwrap(e.nextCuePoint(after: 0, zonesOnly: true))
        XCTAssertEqual(p, 6000 - 1000 - 40, accuracy: 0.001)
        XCTAssertEqual(e.skipAheadPoint(after: 0) ?? 0, 5850, accuracy: 0.001)
    }

    func testStateMachine() {
        XCTAssertTrue(TripStateMachine.canMove(.ready, .running))
        XCTAssertFalse(TripStateMachine.canMove(.arrived, .running))
        XCTAssertFalse(TripStateMachine.canMove(.cancelled, .paused))
        XCTAssertEqual(SimulationMath.progressMeters(elapsed: 540, total: 1080, length: 8200), 4100, accuracy: 0.001)
        XCTAssertTrue(RestReminder.shouldNotify(previous: 7199, current: 7200, alreadyShown: false))
        XCTAssertFalse(RestReminder.shouldNotify(previous: 7199, current: 7200, alreadyShown: true))
    }
}
