import XCTest
@testable import AnsimGilCore

final class MeasurementTests: XCTestCase {
    /// 2026-12-01 14:00 서울(낮)
    private let day = ISO8601DateFormatter().date(from: "2026-12-01T05:00:00Z")!

    private func run(_ samples: [LocationSample], origin: DataOrigin = .measured) -> (DrivingRecorder, [DrivingRecorder.Output]) {
        let r = DrivingRecorder(origin: origin)
        var out: [DrivingRecorder.Output] = []
        for s in samples { out += r.ingest(s) }
        return (r, out)
    }

    private func ended(_ out: [DrivingRecorder.Output]) -> [MeasuredTrip] {
        out.compactMap { if case let .tripEnded(t) = $0 { t } else { nil } }
    }

    func testSampleDriveDetectsOneTripAndEvents() throws {
        let samples = SampleDrive.samples(start: day)
        let (_, out) = run(samples)
        XCTAssertEqual(out.filter { if case .tripStarted = $0 { true } else { false } }.count, 1)
        let trips = ended(out)
        XCTAssertEqual(trips.count, 1)
        let t = try XCTUnwrap(trips.first)
        XCTAssertEqual(t.count(.hardAccel), 1)
        XCTAssertEqual(t.count(.hardBrake), 1)
        // 전체 이동 거리(시작 전 몇 초 제외)와 거의 같아야 한다
        let total = samples.reduce(0) { $0 + $1.speed }
        XCTAssertEqual(t.distanceMeters, total, accuracy: total * 0.03)
        XCTAssertEqual(t.nightDistanceMeters, 0)
        XCTAssertEqual(t.gapCount, 0)
        XCTAssertNil(t.driverConfirmed)
        XCTAssertFalse(t.countsAsDriving, "운전자 확인 전에는 점수에 쓰지 않는다")
    }

    func testGentleDrivingHasNoEvents() {
        var samples: [LocationSample] = []
        for i in 0..<200 {
            let v = min(14, Double(i) * 0.8)
            samples.append(LocationSample(time: day.addingTimeInterval(Double(i)), latitude: 37.5 + Double(i) * 0.0001, longitude: 127, speed: v, horizontalAccuracy: 8))
        }
        let (r, out) = run(samples)
        XCTAssertTrue(r.isDriving)
        XCTAssertTrue(ended(out).isEmpty)
        XCTAssertEqual(r.live?.hardAccel, 0)
        XCTAssertEqual(r.live?.hardBrake, 0)
    }

    func testShortStopDoesNotSplitTrip() {
        var speeds = Array(repeating: 12.0, count: 30) + Array(repeating: 0.0, count: 60) + Array(repeating: 12.0, count: 30)
        speeds += Array(repeating: 0.0, count: 200)
        let samples = speeds.enumerated().map { i, v in
            LocationSample(time: day.addingTimeInterval(Double(i)), latitude: 37.5 + Double(i) * 0.0001, longitude: 127, speed: v, horizontalAccuracy: 5)
        }
        XCTAssertEqual(ended(run(samples).1).count, 1, "신호 대기 같은 짧은 정차는 별도 주행으로 나누지 않는다")
    }

    func testWalkingDoesNotStartTrip() {
        let samples = (0..<300).map { i in
            LocationSample(time: day.addingTimeInterval(Double(i)), latitude: 37.5, longitude: 127, speed: 1.4, horizontalAccuracy: 5)
        }
        let (r, out) = run(samples)
        XCTAssertFalse(r.isDriving)
        XCTAssertTrue(out.isEmpty)
    }

    func testBadAccuracyAndInvalidSpeedAreIgnored() {
        var samples = SampleDrive.samples(start: day)
        // 급감속 구간을 정확도가 나쁜 자료로 바꾸면 그 이벤트는 생기지 않는다
        for i in samples.indices where samples[i].speed == 13.0 { samples[i].horizontalAccuracy = 80 }
        let t = ended(run(samples).1).first
        XCTAssertEqual(t?.count(.hardBrake), 0)
        XCTAssertEqual(t?.count(.hardAccel), 1)
    }

    func testGapIsCountedAndNotIntegrated() throws {
        var samples = SampleDrive.samples(start: day)
        // 60~89초 자료가 빠진 것처럼 만든다 (앱이 화면에서 사라짐)
        samples.removeSubrange(60..<90)
        let t = try XCTUnwrap(ended(run(samples).1).first)
        XCTAssertEqual(t.gapCount, 1)
        let total = SampleDrive.samples(start: day).reduce(0) { $0 + $1.speed }
        XCTAssertLessThan(t.distanceMeters, total - 300)
    }

    func testNightDistance() throws {
        // 22:00 서울(13:00Z)
        let night = ISO8601DateFormatter().date(from: "2026-12-01T13:00:00Z")!
        let t = try XCTUnwrap(ended(run(SampleDrive.samples(start: night)).1).first)
        XCTAssertEqual(t.nightDistanceMeters, t.distanceMeters, accuracy: 1)
    }

    func testFlushEndsTrip() {
        let samples = Array(SampleDrive.samples(start: day).prefix(100))
        let (r, _) = run(samples)
        XCTAssertTrue(r.isDriving)
        let t = r.flush(at: day.addingTimeInterval(200))
        XCTAssertNotNil(t)
        XCTAssertFalse(r.isDriving)
        XCTAssertEqual(t?.end, samples.last?.time)
    }

    /// 시뮬레이터에서 발견: 멈추면 위치가 더 오지 않아 주행이 끝나지 않을 수 있다. 시간 경과로 끝내야 한다.
    func testTickEndsTripWhenUpdatesStop() {
        let r = DrivingRecorder()
        let moving = Array(SampleDrive.samples(start: day).prefix(80))
        for s in moving { _ = r.ingest(s) }
        XCTAssertTrue(r.isDriving)
        let last = moving.last!.time
        XCTAssertNil(r.tick(now: last.addingTimeInterval(60)))
        // 멈춘 자료 하나만 오고 그 뒤로 끊김
        _ = r.ingest(LocationSample(time: last.addingTimeInterval(1), latitude: 37.6, longitude: 126.97, speed: 0, horizontalAccuracy: 5))
        let t = r.tick(now: last.addingTimeInterval(1 + 181))
        XCTAssertNotNil(t)
        XCTAssertEqual(t?.end, last.addingTimeInterval(1))
        XCTAssertFalse(r.isDriving)
    }

    func testInteractionsCountOnlyWhileMoving() {
        let r = DrivingRecorder()
        r.noteInteraction()
        for s in SampleDrive.samples(start: day).prefix(60) { _ = r.ingest(s) }
        r.noteInteraction(); r.noteInteraction()
        let t = r.flush(at: day.addingTimeInterval(60))
        XCTAssertEqual(t?.interactionsWhileMoving, 2)
    }

    // MARK: 집계·기준선

    private func trip(daysAfter: Int, km: Double, accel: Int, brake: Int, night: Double = 0, confirmed: Bool? = true,
                      origin: DataOrigin = .measured, hours: Double = 0.5, touches: Int = 0) -> MeasuredTrip {
        let start = day.addingTimeInterval(Double(daysAfter) * 86400)
        let ev = (0..<accel).map { _ in DrivingEvent(kind: .hardAccel, time: start, latitude: 0, longitude: 0, value: 3) }
            + (0..<brake).map { _ in DrivingEvent(kind: .hardBrake, time: start, latitude: 0, longitude: 0, value: -4) }
        return MeasuredTrip(id: UUID().uuidString, start: start, end: start.addingTimeInterval(hours * 3600), distanceMeters: km * 1000,
                            nightDistanceMeters: night * 1000, events: ev, gapCount: 0, interactionsWhileMoving: touches,
                            driverConfirmed: confirmed, origin: origin)
    }

    func testBaselineCollectingThenCompared() {
        let trips = [trip(daysAfter: 0, km: 30, accel: 2, brake: 3), trip(daysAfter: 10, km: 40, accel: 1, brake: 3),
                     trip(daysAfter: 40, km: 60, accel: 0, brake: 2), trip(daysAfter: 50, km: 20, accel: 1, brake: 1),
                     trip(daysAfter: 45, km: 500, accel: 9, brake: 9, confirmed: false),       // 동승: 제외
                     trip(daysAfter: 46, km: 500, accel: 9, brake: 9, origin: .fixture)]       // 샘플: 제외
        guard case let .collecting(d, base) = MeasuredStats.baseline(trips, now: day.addingTimeInterval(12 * 86400)) else { return XCTFail() }
        XCTAssertEqual(d, 13)
        XCTAssertEqual(base.distanceKm, 70, accuracy: 0.001)
        guard case let .compared(c) = MeasuredStats.baseline(trips, now: day.addingTimeInterval(55 * 86400)) else { return XCTFail() }
        XCTAssertEqual(c.recent.distanceKm, 80, accuracy: 0.001)
        XCTAssertEqual(c.metrics[0].change, .percent((1.0 / 80 - 3.0 / 70) / (3.0 / 70) * 100))
        if case .none = MeasuredStats.baseline([], now: day) {} else { XCTFail() }
    }

    func testBenefitItemsUseMeasuredTrips() {
        let trips = [trip(daysAfter: -2, km: 40, accel: 1, brake: 1, night: 10),
                     trip(daysAfter: -1, km: 60, accel: 0, brake: 1, hours: 2.5, touches: 3)]
        let items = BenefitCalculator.items(trips: [], checks: [], measured: trips, now: day)
        let byName = Dictionary(uniqueKeysWithValues: items.map { ($0.name, $0) })
        XCTAssertEqual(byName["위험 시간 회피"]?.points, 18)        // 20 × (1 − 10/100)
        XCTAssertEqual(byName["휴식 준수"]?.points, 5)               // 2회 중 1회만 2시간 이내
        XCTAssertEqual(byName["운전 중 휴대폰 미사용"]?.points, 5)   // 2회 중 1회 화면 조작 없음
        XCTAssertNil(byName["개인 기준선 개선"]?.points, "기준선 수집 중")
        // 동승 기록만 있으면 측정 전
        let none = BenefitCalculator.items(trips: [], checks: [], measured: [trip(daysAfter: -1, km: 50, accel: 0, brake: 0, confirmed: false)], now: day)
        XCTAssertNil(none.first { $0.name == "위험 시간 회피" }?.points)
    }

    func testBaselineImprovementPoints() {
        let trips = [trip(daysAfter: -60, km: 300, accel: 6, brake: 9), trip(daysAfter: -10, km: 300, accel: 3, brake: 6)]
        let item = BenefitCalculator.items(trips: [], checks: [], measured: trips, now: day).first { $0.name == "개인 기준선 개선" }
        // 급가속 −50%, 급감속 −33.3% → 평균 −41.7% → 10 + 20.8 → 최대 20
        XCTAssertEqual(item?.points, 20)
    }

    func testPledgeStatusFromMeasuredTrips() {
        let ok = [trip(daysAfter: -1, km: 10, accel: 0, brake: 0)]
        let nightTrip = [trip(daysAfter: -1, km: 10, accel: 0, brake: 0, night: 2)]
        XCTAssertEqual(PledgeChecker.status(.daytime, measured: [], now: day), .unchecked)
        XCTAssertEqual(PledgeChecker.status(.daytime, measured: ok, now: day), .checkedOK)
        XCTAssertEqual(PledgeChecker.status(.daytime, measured: nightTrip, now: day), .checkedMissed)
        XCTAssertEqual(PledgeChecker.status(.maxTwoHours, measured: [trip(daysAfter: -1, km: 10, accel: 0, brake: 0, hours: 3)], now: day), .checkedMissed)
        XCTAssertEqual(PledgeChecker.status(.nearHome, measured: ok, now: day), .unchecked)
    }
}
