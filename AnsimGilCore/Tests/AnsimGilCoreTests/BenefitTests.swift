import XCTest
@testable import AnsimGilCore

final class BenefitTests: XCTestCase {
    private let now = ISO8601DateFormatter().date(from: "2026-12-01T05:00:00Z")!

    private func trip(_ kind: RouteKind, passed: [String] = [], hoursAgo: Double) -> TripRecord {
        let start = now.addingTimeInterval(-hoursAgo * 3600)
        return TripRecord(id: UUID().uuidString, routeKind: kind, routeId: kind == .avoidance ? "R02" : "R01", destinationName: "예시 병원",
                          distanceMeters: 8200, scenarioSeconds: 1080, startedAt: start, endedAt: start.addingTimeInterval(1080),
                          status: .arrived, origin: .simulation, avoidedZoneNames: kind == .avoidance ? ["병원 앞 교차로"] : [],
                          passedZoneNames: passed, cueCount: 0)
    }

    func testNoRecordsMeansNoTotal() {
        let items = BenefitCalculator.items(trips: [], checks: [], now: now)
        XCTAssertEqual(items.count, 6)
        XCTAssertEqual(items.reduce(0) { $0 + $1.maxPoints }, 100)
        XCTAssertNil(BenefitCalculator.measuredTotal(items))
        XCTAssertNil(BenefitCalculator.monthlyPoints(items))
    }

    func testRouteChoiceCountsOnlyTripsWithZones() {
        let trips = [trip(.avoidance, hoursAgo: 5), trip(.avoidance, hoursAgo: 30), trip(.baseline, passed: ["병원 앞 교차로"], hoursAgo: 50),
                     trip(.baseline, hoursAgo: 70)]  // 구간과 상관없는 주행은 제외
        let item = BenefitCalculator.items(trips: trips, checks: [], now: now)[0]
        XCTAssertEqual(item.points, 17) // 25 × 2/3
        guard case let .measured(_, basis) = item.status else { return XCTFail() }
        XCTAssertTrue(basis.contains("3회 중 우회 2회"))
    }

    func testOldTripsAreOutsidePeriod() {
        let items = BenefitCalculator.items(trips: [trip(.avoidance, hoursAgo: 24 * 40)], checks: [], now: now)
        XCTAssertNil(items[0].points)
    }

    func testConditionCheckMustBeBeforeDepartureAndAnswered() {
        let t1 = trip(.avoidance, hoursAgo: 2), t2 = trip(.baseline, passed: ["X"], hoursAgo: 30)
        let checks = [
            ConditionCheck(date: t1.startedAt.addingTimeInterval(-600), answers: [.sleep: 0], skipped: false), // 인정
            ConditionCheck(date: t2.startedAt.addingTimeInterval(-600), answers: [:], skipped: true),          // 건너뜀
            ConditionCheck(date: t2.startedAt.addingTimeInterval(600), answers: [.sleep: 0], skipped: false),  // 출발 뒤
        ]
        let item = BenefitCalculator.items(trips: [t1, t2], checks: checks, now: now)[3]
        XCTAssertEqual(item.name, "컨디션 체크 참여")
        XCTAssertEqual(item.points, 8) // 15 × 1/2 = 7.5 → 8
    }

    func testTotalsAndPointsUseMeasuredItemsOnly() throws {
        let t = trip(.avoidance, hoursAgo: 1)
        let checks = [ConditionCheck(date: t.startedAt.addingTimeInterval(-60), answers: [.body: 0], skipped: false)]
        let items = BenefitCalculator.items(trips: [t], checks: checks, now: now)
        let total = try XCTUnwrap(BenefitCalculator.measuredTotal(items))
        XCTAssertEqual(total.points, 40)
        XCTAssertEqual(total.max, 40)
        XCTAssertEqual(BenefitCalculator.monthlyPoints(items), 400)
    }

    func testZoneFamilyVoiceDecodesFromOldData() throws {
        // 이전 버전에 저장된 구간(familyVoiceId 없음)도 읽혀야 한다.
        let old = #"{"id":"Z","name":"a","point":{"x":0,"y":0},"radiusMeters":100,"reason":"narrowView","memo":"","avoidEnabled":true,"guidanceEnabled":true,"voiceChoice":"family","origin":"selfReported","createdAt":0,"updatedAt":0}"#
        let z = try JSONDecoder().decode(CautionZone.self, from: Data(old.utf8))
        XCTAssertNil(z.familyVoiceId)
        XCTAssertEqual(z.voiceChoice, .family)
    }
}
