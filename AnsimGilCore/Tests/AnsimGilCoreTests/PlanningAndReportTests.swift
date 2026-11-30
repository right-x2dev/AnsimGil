import XCTest
@testable import AnsimGilCore

final class DepartureTests: XCTestCase {
    private let day = AppTime.date(on: ISO8601DateFormatter().date(from: "2026-12-01T03:00:00Z")!, hour: 12, minute: 0)

    private func weather(observedAt: Date? = nil) -> WeatherInfo {
        WeatherInfo(sunrise: AppTime.date(on: day, hour: 7, minute: 20), sunset: AppTime.date(on: day, hour: 17, minute: 15),
                    precipitationHours: [AppTime.date(on: day, hour: 19, minute: 0), AppTime.date(on: day, hour: 20, minute: 0)],
                    observedAt: observedAt ?? AppTime.date(on: day, hour: 9, minute: 0), isExample: true)
    }

    // T14
    func testFineBeforeSunset() {
        let r = DepartureAdvisor.advise(planned: AppTime.date(on: day, hour: 14, minute: 0), routeMinutes: 18, weather: weather(), now: AppTime.date(on: day, hour: 10, minute: 0))
        XCTAssertEqual(r.advice, .fine(target: AppTime.date(on: day, hour: 16, minute: 45)))
        XCTAssertFalse(r.suggestHoldOff)
    }

    func testLeaveEarlier() {
        let r = DepartureAdvisor.advise(planned: AppTime.date(on: day, hour: 16, minute: 40), routeMinutes: 18, weather: weather(), now: AppTime.date(on: day, hour: 10, minute: 0))
        XCTAssertEqual(r.advice, .leaveEarlier(recommended: AppTime.date(on: day, hour: 16, minute: 27), minutesEarlier: 13))
    }

    func testNeverRecommendPast() {
        let r = DepartureAdvisor.advise(planned: AppTime.date(on: day, hour: 16, minute: 40), routeMinutes: 18, weather: weather(observedAt: AppTime.date(on: day, hour: 16, minute: 0)), now: AppTime.date(on: day, hour: 16, minute: 30))
        XCTAssertEqual(r.advice, .tooLateToday)
    }

    func testBeforeSunrise() {
        let r = DepartureAdvisor.advise(planned: AppTime.date(on: day, hour: 6, minute: 0), routeMinutes: 18, weather: weather(), now: AppTime.date(on: day, hour: 5, minute: 0))
        XCTAssertEqual(r.advice, .leaveLater(recommended: AppTime.date(on: day, hour: 7, minute: 20)))
    }

    func testRainOverlapSuggestsHoldOff() {
        let r = DepartureAdvisor.advise(planned: AppTime.date(on: day, hour: 19, minute: 30), routeMinutes: 24, weather: weather(), now: AppTime.date(on: day, hour: 10, minute: 0))
        XCTAssertEqual(r.precipitationDuringTrip?.count, 1)
        XCTAssertTrue(r.suggestHoldOff)
    }

    func testMissingOrStaleWeatherIsNotSunny() {
        let r1 = DepartureAdvisor.advise(planned: day, routeMinutes: 18, weather: nil, now: day)
        XCTAssertEqual(r1.advice, .noWeather(reason: "날씨 정보를 가져오지 못했어요"))
        XCTAssertNil(r1.precipitationDuringTrip)
        let stale = DepartureAdvisor.advise(planned: day, routeMinutes: 18, weather: weather(observedAt: day.addingTimeInterval(-7 * 3600)), now: day)
        if case .noWeather = stale.advice {} else { XCTFail() }
    }

    /// 서울 12월 1일 일출 약 7:30, 일몰 약 17:14 (한국천문연구원 공개값과 수 분 이내).
    func testSunCalculatorSeoul() throws {
        let cal = AppTime.calendar
        let rise = try XCTUnwrap(SunCalculator.sunrise(on: day))
        let set = try XCTUnwrap(SunCalculator.sunset(on: day))
        let r = cal.dateComponents([.hour, .minute], from: rise)
        let s = cal.dateComponents([.hour, .minute], from: set)
        let riseMin = r.hour! * 60 + r.minute!, setMin = s.hour! * 60 + s.minute!
        XCTAssertEqual(Double(riseMin), 7 * 60 + 30, accuracy: 5)
        XCTAssertEqual(Double(setMin), 17 * 60 + 14, accuracy: 5)
        XCTAssertEqual(cal.component(.day, from: rise), 1)
    }

    func testSunCalculatorSummer() throws {
        let june = AppTime.date(on: ISO8601DateFormatter().date(from: "2026-06-21T03:00:00Z")!, hour: 12, minute: 0)
        let s = AppTime.calendar.dateComponents([.hour, .minute], from: try XCTUnwrap(SunCalculator.sunset(on: june)))
        XCTAssertEqual(Double(s.hour! * 60 + s.minute!), 19 * 60 + 57, accuracy: 5)
    }

    func testConditionSuggestRest() {
        XCTAssertFalse(ConditionCheck(date: day, answers: [.sleep: 0, .body: 1, .dizzy: 0], skipped: false).suggestRest)
        XCTAssertTrue(ConditionCheck(date: day, answers: [.dizzy: 1], skipped: false).suggestRest)
        XCTAssertTrue(ConditionCheck(date: day, answers: [.body: 2], skipped: false).suggestRest)
        XCTAssertFalse(ConditionCheck(date: day, answers: [:], skipped: true).suggestRest)
    }
}

final class BaselineAndShareTests: XCTestCase {
    private let ref = ISO8601DateFormatter().date(from: "2026-12-01T03:00:00Z")!

    private func stats(_ km: Double, accel: Int, brake: Int, night: Double = 0, origin: DataOrigin = .fixture) -> PeriodStats {
        PeriodStats(label: "기간", start: ref, end: ref, distanceKm: km, hardAccelCount: accel, hardBrakeCount: brake, nightDistanceKm: night, origin: origin)
    }

    // T15
    func testExampleComparison() {
        let c = ExampleRecords.comparison(reference: ref)
        XCTAssertEqual(c.metrics[0].change, .percent(-25))
        guard case let .percent(v) = c.metrics[1].change else { return XCTFail() }
        XCTAssertEqual(v, -33.333, accuracy: 0.01)
        XCTAssertEqual(c.recent.nightRatio ?? 0, 0.1, accuracy: 0.0001)
    }

    func testEdgeCases() {
        let short = BaselineCalculator.compare(previous: stats(40, accel: 2, brake: 2), recent: stats(600, accel: 1, brake: 1))!
        XCTAssertEqual(short.metrics[0].change, .insufficientData)
        let zero = BaselineCalculator.compare(previous: stats(0, accel: 0, brake: 0), recent: stats(0, accel: 0, brake: 0))!
        XCTAssertNil(zero.metrics[0].previousPer100)
        XCTAssertEqual(zero.metrics[0].change, .insufficientData)
        let fresh = BaselineCalculator.compare(previous: stats(100, accel: 0, brake: 0), recent: stats(100, accel: 3, brake: 0))!
        XCTAssertEqual(fresh.metrics[0].change, .newThisPeriod)
        XCTAssertEqual(fresh.metrics[1].change, .noneBoth)
    }

    // T16
    func testMixedOriginNotCompared() {
        XCTAssertNil(BaselineCalculator.compare(previous: stats(600, accel: 1, brake: 1, origin: .fixture), recent: stats(600, accel: 1, brake: 1, origin: .measured)))
    }

    func testInsightsHaveBasisAndSuggestion() {
        let insights = ReportInsights.make(ExampleRecords.comparison(reference: ref))
        XCTAssertEqual(insights.count, 3)
        XCTAssertTrue(insights.allSatisfy { !$0.basis.isEmpty && !$0.suggestion.isEmpty })
        XCTAssertTrue(insights[0].basis.contains("20% → 10%"))
        // 판정 문구를 쓰지 않는다
        let all = insights.map { $0.title + $0.basis + $0.suggestion }.joined()
        for banned in ["운전 가능", "중단해야", "위험 등급", "안전 보장"] { XCTAssertFalse(all.contains(banned)) }
    }

    func testIncreaseInsightSuggestsTalking() {
        let c = BaselineCalculator.compare(previous: stats(600, accel: 6, brake: 6, night: 60), recent: stats(600, accel: 6, brake: 12, night: 120))!
        let i = ReportInsights.make(c)
        XCTAssertTrue(i.contains { $0.title == "밤 운전이 늘었어요" && $0.tone == .lookTogether })
        XCTAssertTrue(i.contains { $0.title == "급감속이 늘었어요" && $0.suggestion.contains("주의 구간") })
    }

    private var plan: PlanShareSource {
        PlanShareSource(routeKind: .avoidance, destinationName: "예시 병원", zones: [(name: "병원 앞 교차로", reason: "시야가 좁아요")])
    }

    // T17
    func testNothingSelectedProducesNothing() {
        XCTAssertNil(ShareComposer.compose(ShareSelection(), plan: plan, report: ReportShareSource(originLabel: "예시 자료", comparison: ExampleRecords.comparison(reference: ref))))
    }

    // T18
    func testOnlySelectedFieldsLeak() throws {
        var s = ShareSelection()
        s.routeChoice = true
        let p = try XCTUnwrap(ShareComposer.compose(s, plan: plan, report: nil))
        XCTAssertEqual(p.text, "다음 외출 때는 등록한 주의 구간을 피해서 가기로 했어요.")
        XCTAssertFalse(p.text.contains("병원"))
        s.destinationName = true; s.zoneNames = true
        let p2 = try XCTUnwrap(ShareComposer.compose(s, plan: plan, report: nil))
        XCTAssertEqual(p2.text, "예시 병원 갈 때는 '병원 앞 교차로'을(를) 피해서 가기로 했어요.")
        XCTAssertFalse(p2.text.contains("시야"))
    }

    func testReportLines() throws {
        var s = ShareSelection()
        s.periodChange = true; s.insights = true
        let p = try XCTUnwrap(ShareComposer.compose(s, plan: nil, report: ReportShareSource(originLabel: "예시 자료", comparison: ExampleRecords.comparison(reference: ref))))
        XCTAssertTrue(p.lines.contains("급가속: 100km당 2회 → 1.5회, 25% 줄었어요"))
        XCTAssertTrue(p.text.contains("밤 운전이 줄었어요"))
        XCTAssertFalse(p.text.contains("운전 요약"))
    }

    func testBenefitExample() {
        XCTAssertEqual(BenefitExample.demo.maxTotal, 100)
        XCTAssertEqual(BenefitExample.demo.exampleTotal, 80)
        XCTAssertTrue(BenefitExample.demo.meetsExampleThreshold)
        XCTAssertEqual(Fmt.won(5900), "5,900원")
    }
}
