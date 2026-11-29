package com.idmlab.ansimgil.domain

import java.time.LocalDate

/** 한 기간의 주행 집계. 출처가 다른 기간끼리는 비교·합산하지 않는다. */
data class PeriodStats(
    val label: String,
    val start: LocalDate,
    val endInclusive: LocalDate,
    val distanceKm: Double,
    val hardAccelCount: Int,
    val hardBrakeCount: Int,
    val nightDistanceKm: Double,
    val origin: DataOrigin,
) {
    fun per100Km(count: Int): Double? = if (distanceKm > 0.0) count / distanceKm * 100.0 else null
    val nightRatio: Double? get() = if (distanceKm > 0.0) nightDistanceKm / distanceKm else null
}

sealed interface MetricChange {
    /** 양쪽 중 하나라도 유효 거리가 기준 미만. 변화율을 계산하지 않는다. */
    data object InsufficientData : MetricChange

    /** 이전 기간 0회에서 이번 기간에 새로 생김. 무한대 변화율을 쓰지 않는다. */
    data object NewThisPeriod : MetricChange

    /** 두 기간 모두 0회. */
    data object NoneBoth : MetricChange

    /** 변화율(%). 음수면 감소. */
    data class Percent(val value: Double) : MetricChange
}

data class MetricComparison(
    val name: String,
    val previousCount: Int,
    val recentCount: Int,
    val previousPer100: Double?,
    val recentPer100: Double?,
    val change: MetricChange,
)

sealed interface BaselineComparison {
    data class Compared(
        val previous: PeriodStats,
        val recent: PeriodStats,
        val metrics: List<MetricComparison>,
    ) : BaselineComparison

    /** 출처가 달라 비교하지 않음. */
    data object MixedOrigin : BaselineComparison
}

/**
 * 개인 기준선 비교(F09). 100km당 횟수 = 이벤트 수 ÷ 유효 거리(km) × 100.
 * 양쪽 유효 거리가 각각 50km 미만이면 변화율 계산을 보류한다. 거리가 0이면 나누지 않는다.
 */
object BaselineCalculator {
    const val MIN_DISTANCE_KM = 50.0
    const val BASELINE_DAYS = 30L

    fun compare(previous: PeriodStats, recent: PeriodStats): BaselineComparison {
        if (previous.origin != recent.origin) return BaselineComparison.MixedOrigin
        val enough = previous.distanceKm >= MIN_DISTANCE_KM && recent.distanceKm >= MIN_DISTANCE_KM
        fun metric(name: String, prev: Int, rec: Int): MetricComparison {
            val p100 = previous.per100Km(prev)
            val r100 = recent.per100Km(rec)
            val change = when {
                !enough || p100 == null || r100 == null -> MetricChange.InsufficientData
                prev == 0 && rec == 0 -> MetricChange.NoneBoth
                prev == 0 -> MetricChange.NewThisPeriod
                else -> MetricChange.Percent((r100 - p100) / p100 * 100.0)
            }
            return MetricComparison(name, prev, rec, p100, r100, change)
        }
        return BaselineComparison.Compared(
            previous,
            recent,
            listOf(
                metric("급가속", previous.hardAccelCount, recent.hardAccelCount),
                metric("급감속", previous.hardBrakeCount, recent.hardBrakeCount),
            ),
        )
    }

    /** 첫 실제 기록일부터 30일이 기준선 기간. 실제 기록이 없으면 null(기록을 모으는 중). */
    fun baselinePeriod(firstMeasuredDate: LocalDate?): ClosedRange<LocalDate>? =
        firstMeasuredDate?.let { it..it.plusDays(BASELINE_DAYS - 1) }
}

/**
 * 월간 그래프·비교용 예시 자료(명세 10장). 실제 측정 기록과 별도로 둔다.
 * 수치는 고정이고, 기간은 기준일(화면에서는 앱 시계의 오늘) 전날까지로 잡아 미래 날짜가 보이지 않게 한다.
 */
object ExampleRecords {
    /** 시험용 고정 기준일. */
    val REFERENCE_DATE: LocalDate = LocalDate.of(2026, 12, 1)

    val previous: PeriodStats get() = previousFor(REFERENCE_DATE)
    val recent: PeriodStats get() = recentFor(REFERENCE_DATE)

    fun previousFor(referenceDate: LocalDate) = PeriodStats(
        label = "이전 30일",
        start = referenceDate.minusDays(60),
        endInclusive = referenceDate.minusDays(31),
        distanceKm = 600.0,
        hardAccelCount = 12,
        hardBrakeCount = 18,
        nightDistanceKm = 120.0,
        origin = DataOrigin.FIXTURE,
    )

    fun recentFor(referenceDate: LocalDate) = PeriodStats(
        label = "최근 30일",
        start = referenceDate.minusDays(30),
        endInclusive = referenceDate.minusDays(1),
        distanceKm = 600.0,
        hardAccelCount = 9,
        hardBrakeCount = 12,
        nightDistanceKm = 60.0,
        origin = DataOrigin.FIXTURE,
    )
}
