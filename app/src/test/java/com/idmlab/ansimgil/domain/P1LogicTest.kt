package com.idmlab.ansimgil.domain

import com.idmlab.ansimgil.service.report.PlanShareSelection
import com.idmlab.ansimgil.service.report.PlanShareSource
import com.idmlab.ansimgil.service.report.ReportShareSource
import com.idmlab.ansimgil.service.report.ShareComposer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class P1LogicTest {
    private val seoul: ZoneId = ZoneId.of("Asia/Seoul")
    private val day: LocalDate = LocalDate.of(2026, 12, 1)

    private fun at(h: Int, m: Int, d: LocalDate = day): Instant = d.atTime(LocalTime.of(h, m)).atZone(seoul).toInstant()

    private fun weather(d: LocalDate = day, observed: Instant = at(8, 0, d)) = WeatherInfo(
        sunrise = at(7, 20, d),
        sunset = at(17, 15, d),
        precipitationHours = listOf(at(19, 0, d)),
        observedAt = observed,
        isExample = true,
    )

    // ---- T14 출발 추천 ----

    @Test
    fun t14_fine_when_arriving_before_target() {
        val r = DepartureAdvisor.advise(at(14, 0), 18, weather(), now = at(9, 0))
        val a = r.advice as DepartureAdvice.Fine
        assertEquals(at(14, 18), a.arrival)
        assertEquals(at(16, 45), a.targetArrival)
        assertTrue(r.precipitationDuringTrip!!.isEmpty())
    }

    @Test
    fun t14_future_recommendation_is_back_calculated() {
        val r = DepartureAdvisor.advise(at(16, 40), 24, weather(), now = at(9, 0))
        val a = r.advice as DepartureAdvice.LeaveEarlier
        assertEquals(at(16, 21), a.recommended)
        assertEquals(19L, a.minutesEarlier)
    }

    @Test
    fun t14_past_recommendation_is_not_suggested() {
        val r = DepartureAdvisor.advise(at(16, 40), 24, weather(observed = at(16, 0)), now = at(16, 30))
        assertTrue(r.advice is DepartureAdvice.TooLateToday)
    }

    @Test
    fun t14_before_sunrise_recommends_after_sunrise() {
        val r = DepartureAdvisor.advise(at(5, 30), 18, weather(), now = at(5, 0))
        val a = r.advice as DepartureAdvice.LeaveLater
        assertEquals(at(7, 20), a.recommended)
    }

    @Test
    fun t14_midnight_boundary() {
        // 23:50 출발 → 다음 날 00:08 도착. 같은 날 일몰 기준 권장 시각은 이미 지남
        val late = DepartureAdvisor.advise(at(23, 50), 18, weather(observed = at(23, 0)), now = at(23, 45))
        assertTrue(late.advice is DepartureAdvice.TooLateToday)
        assertEquals(at(0, 8, day.plusDays(1)), late.advice.arrival)
        // 자정 넘어 00:20 출발 → 그날 해 뜬 뒤 출발 권장
        val next = day.plusDays(1)
        val early = DepartureAdvisor.advise(at(0, 20, next), 18, weather(next, at(0, 0, next)), now = at(0, 10, next))
        assertEquals(at(7, 20, next), (early.advice as DepartureAdvice.LeaveLater).recommended)
    }

    @Test
    fun t14_precipitation_overlap_and_missing_weather() {
        val r = DepartureAdvisor.advise(at(18, 50), 18, weather(), now = at(9, 0))
        assertEquals(listOf(at(19, 0)), r.precipitationDuringTrip)
        val none = DepartureAdvisor.advise(at(14, 0), 18, null, now = at(9, 0))
        assertTrue(none.advice is DepartureAdvice.NoWeather)
        assertNull(none.precipitationDuringTrip)
        val stale = DepartureAdvisor.advise(at(14, 0), 18, weather(observed = at(1, 0)), now = at(9, 0))
        assertTrue(stale.advice is DepartureAdvice.NoWeather)
    }

    @Test
    fun condition_rest_suggestion_and_skip() {
        val ok = ConditionAnswers(mapOf(ConditionQuestion.SLEEP to 0, ConditionQuestion.BODY to 1, ConditionQuestion.DIZZY to 0), false)
        assertFalse(ok.suggestRest)
        val dizzy = ok.copy(answers = ok.answers + (ConditionQuestion.DIZZY to 1))
        assertTrue(dizzy.suggestRest)
        val badBody = ok.copy(answers = ok.answers + (ConditionQuestion.BODY to 2))
        assertTrue(badBody.suggestRest)
        val skipped = ConditionAnswers.skippedAll()
        assertFalse(skipped.suggestRest)
        assertTrue(skipped.answers.values.all { it == null })
    }

    @Test
    fun rest_reminder_fires_once_at_two_hours() {
        assertFalse(RestReminder.shouldNotify(7000.0, 7100.0, false))
        assertTrue(RestReminder.shouldNotify(7199.0, 7201.0, false))
        assertFalse(RestReminder.shouldNotify(7199.0, 7201.0, true))
        assertFalse(RestReminder.shouldNotify(7300.0, 7400.0, false))
    }

    // ---- T15 개인 비교 ----

    @Test
    fun t15_example_comparison_values() {
        val c = BaselineCalculator.compare(ExampleRecords.previous, ExampleRecords.recent) as BaselineComparison.Compared
        val accel = c.metrics[0]
        assertEquals(2.0, accel.previousPer100!!, 1e-9)
        assertEquals(1.5, accel.recentPer100!!, 1e-9)
        assertEquals(-25.0, (accel.change as MetricChange.Percent).value, 1e-9)
        val brake = c.metrics[1]
        assertEquals(3.0, brake.previousPer100!!, 1e-9)
        assertEquals(2.0, brake.recentPer100!!, 1e-9)
        assertEquals(-33.333, (brake.change as MetricChange.Percent).value, 1e-3)
        assertEquals(0.2, ExampleRecords.previous.nightRatio!!, 1e-9)
        assertEquals(0.1, ExampleRecords.recent.nightRatio!!, 1e-9)
    }

    @Test
    fun t15_distance_guard_zero_and_new_events() {
        val short = ExampleRecords.recent.copy(distanceKm = 40.0)
        val c1 = BaselineCalculator.compare(ExampleRecords.previous, short) as BaselineComparison.Compared
        assertTrue(c1.metrics.all { it.change == MetricChange.InsufficientData })

        val zero = ExampleRecords.recent.copy(distanceKm = 0.0)
        assertNull(zero.per100Km(5))
        assertNull(zero.nightRatio)
        val c2 = BaselineCalculator.compare(ExampleRecords.previous, zero) as BaselineComparison.Compared
        assertTrue(c2.metrics.all { it.change == MetricChange.InsufficientData })

        val prevZero = ExampleRecords.previous.copy(hardAccelCount = 0, hardBrakeCount = 0)
        val recentZero = ExampleRecords.recent.copy(hardBrakeCount = 0)
        val c3 = BaselineCalculator.compare(prevZero, recentZero) as BaselineComparison.Compared
        assertEquals(MetricChange.NewThisPeriod, c3.metrics[0].change)
        assertEquals(MetricChange.NoneBoth, c3.metrics[1].change)
    }

    @Test
    fun t16_mixed_origins_are_not_compared() {
        val measured = ExampleRecords.recent.copy(origin = DataOrigin.MEASURED)
        assertEquals(BaselineComparison.MixedOrigin, BaselineCalculator.compare(ExampleRecords.previous, measured))
    }

    @Test
    fun baseline_period_needs_first_measured_record() {
        assertNull(BaselineCalculator.baselinePeriod(null))
        val p = BaselineCalculator.baselinePeriod(day)!!
        assertEquals(day.plusDays(29), p.endInclusive)
    }

    // ---- 사업 예시 ----

    @Test
    fun benefit_example_total_is_computed() {
        assertEquals(100, BenefitExample.DEMO.maxTotal)
        assertEquals(80, BenefitExample.DEMO.exampleTotal)
        assertTrue(BenefitExample.DEMO.meetsExampleThreshold())
        assertTrue(BenefitExample.DEMO.isExample)
    }

    @Test
    fun pledges_unchecked_without_measured_records_or_location() {
        PledgeType.entries.forEach {
            assertEquals(PledgeStatus.UNCHECKED, PledgeChecker.status(it, hasMeasuredTrips = false, hasLocationPermission = true))
        }
        assertEquals(PledgeStatus.UNCHECKED, PledgeChecker.status(PledgeType.NEAR_HOME, true, false))
    }

    // ---- T17·T18 월간 리포트 공유 ----

    @Test
    fun t18_report_fields_only_when_selected() {
        val cmp = BaselineCalculator.compare(ExampleRecords.previous, ExampleRecords.recent) as BaselineComparison.Compared
        val report = ReportShareSource("예시 자료", cmp)
        val plan = PlanShareSource(RouteKind.AVOIDANCE, "예시 병원", listOf("병원 앞 교차로" to "시야가 좁아요"))

        assertNull(ShareComposer.compose(PlanShareSelection(), plan, report))

        val summaryOnly = ShareComposer.compose(PlanShareSelection(monthlySummary = true), plan, report)!!.text
        assertEquals("최근 30일 운전 요약(예시 자료): 주행 600km · 야간 주행 10%", summaryOnly)
        assertFalse(summaryOnly.contains("급"))
        assertFalse(summaryOnly.contains("병원"))

        val changeOnly = ShareComposer.compose(PlanShareSelection(periodChange = true), plan, report)!!.lines
        assertEquals(
            listOf(
                "급가속: 100km당 2회 → 1.5회, 25% 줄었어요",
                "급감속: 100km당 3회 → 2회, 33.3% 줄었어요",
            ),
            changeOnly,
        )

        // 원본이 없으면 선택해도 출력하지 않는다
        assertNull(ShareComposer.compose(PlanShareSelection(monthlySummary = true), plan, null))
        assertNull(ShareComposer.compose(PlanShareSelection(routeChoice = true), null, report))
    }

    @Test
    fun duration_sanity() {
        assertEquals(30, DepartureAdvisor.TARGET_BEFORE_SUNSET.toMinutes())
        assertEquals(Duration.ofHours(6), DepartureAdvisor.MAX_WEATHER_AGE)
    }

    @Test
    fun example_periods_end_before_today_and_keep_values() {
        val today = LocalDate.of(2026, 11, 29)
        val prev = ExampleRecords.previousFor(today)
        val rec = ExampleRecords.recentFor(today)
        assertEquals(LocalDate.of(2026, 11, 28), rec.endInclusive)
        assertTrue(rec.endInclusive.isBefore(today))
        assertTrue(prev.endInclusive.isBefore(rec.start))
        assertEquals(30, prev.start.datesUntil(prev.endInclusive.plusDays(1)).count().toInt())
        assertEquals(30, rec.start.datesUntil(rec.endInclusive.plusDays(1)).count().toInt())
        val c = BaselineCalculator.compare(prev, rec) as BaselineComparison.Compared
        assertEquals(-25.0, (c.metrics[0].change as MetricChange.Percent).value, 1e-9)
    }
}
