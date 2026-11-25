package com.idmlab.ansimgil.domain

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** 날씨·해 시각. 시각은 모두 Instant(UTC)로 두고 표시할 때 Asia/Seoul로 바꾼다. */
data class WeatherInfo(
    val sunrise: Instant,
    val sunset: Instant,
    /** 비·눈이 예상되는 시간대의 시작 시각(1시간 단위). */
    val precipitationHours: List<Instant>,
    val observedAt: Instant,
    val isExample: Boolean,
)

sealed interface DepartureAdvice {
    val plannedDeparture: Instant
    val arrival: Instant

    /** 해 지기 30분 전까지 도착. */
    data class Fine(override val plannedDeparture: Instant, override val arrival: Instant, val targetArrival: Instant) : DepartureAdvice

    /** 일찍 출발하면 해 지기 전 도착 가능. */
    data class LeaveEarlier(
        override val plannedDeparture: Instant,
        override val arrival: Instant,
        val recommended: Instant,
        val minutesEarlier: Long,
    ) : DepartureAdvice

    /** 해 뜨기 전 출발. 해 뜬 뒤 출발을 권함. */
    data class LeaveLater(
        override val plannedDeparture: Instant,
        override val arrival: Instant,
        val recommended: Instant,
    ) : DepartureAdvice

    /** 권장 시각이 이미 지남. 과거에 출발하라고 하지 않는다. */
    data class TooLateToday(override val plannedDeparture: Instant, override val arrival: Instant) : DepartureAdvice

    /** 날씨·해 시각 자료가 없거나 오래됨. 맑음으로 가정하지 않는다. */
    data class NoWeather(override val plannedDeparture: Instant, override val arrival: Instant, val reason: String) : DepartureAdvice
}

data class DepartureResult(
    val advice: DepartureAdvice,
    /** 주행 시간과 겹치는 비·눈 예보 시간(없으면 빈 목록). 날씨 자료가 없으면 null. */
    val precipitationDuringTrip: List<Instant>?,
    val weatherIsExample: Boolean,
    val weatherObservedAt: Instant?,
)

/**
 * 출발 추천(F08). 도착 예정 = 출발 + 경로 소요시간. 목표 도착 = 일몰 30분 전.
 * 늦으면 권장 출발 시각을 역산하고, 그 시각이 이미 지났으면 다른 시간대를 살펴보라고 안내한다.
 */
object DepartureAdvisor {
    val TARGET_BEFORE_SUNSET: Duration = Duration.ofMinutes(30)
    val MAX_WEATHER_AGE: Duration = Duration.ofHours(6)

    fun advise(
        plannedDeparture: Instant,
        routeMinutes: Int,
        weather: WeatherInfo?,
        now: Instant,
        weatherUnavailableReason: String = "날씨 정보를 가져오지 못했어요",
    ): DepartureResult {
        val arrival = plannedDeparture.plus(Duration.ofMinutes(routeMinutes.toLong()))
        if (weather == null) {
            return DepartureResult(DepartureAdvice.NoWeather(plannedDeparture, arrival, weatherUnavailableReason), null, false, null)
        }
        if (Duration.between(weather.observedAt, now) > MAX_WEATHER_AGE) {
            return DepartureResult(
                DepartureAdvice.NoWeather(plannedDeparture, arrival, "날씨 정보를 가져오지 못했어요"),
                null,
                weather.isExample,
                weather.observedAt,
            )
        }
        val target = weather.sunset.minus(TARGET_BEFORE_SUNSET)
        val advice: DepartureAdvice = when {
            plannedDeparture.isBefore(weather.sunrise) ->
                DepartureAdvice.LeaveLater(plannedDeparture, arrival, weather.sunrise)
            !arrival.isAfter(target) -> DepartureAdvice.Fine(plannedDeparture, arrival, target)
            else -> {
                val recommended = target.minus(Duration.ofMinutes(routeMinutes.toLong()))
                if (recommended.isBefore(now) || recommended.isBefore(weather.sunrise)) {
                    DepartureAdvice.TooLateToday(plannedDeparture, arrival)
                } else {
                    DepartureAdvice.LeaveEarlier(
                        plannedDeparture,
                        arrival,
                        recommended,
                        Duration.between(recommended, plannedDeparture).toMinutes(),
                    )
                }
            }
        }
        val rain = weather.precipitationHours.filter { start ->
            val end = start.plus(Duration.ofHours(1))
            start.isBefore(arrival) && end.isAfter(plannedDeparture)
        }
        return DepartureResult(advice, rain, weather.isExample, weather.observedAt)
    }

    /** 일몰 판단에 쓸 날짜: 출발 시각의 현지 날짜. */
    fun localDateOf(instant: Instant, zone: ZoneId) = instant.atZone(zone).toLocalDate()
}

/** 30초 컨디션 체크. 사용자 입력이며 자동 진단으로 표시하지 않는다. */
enum class ConditionQuestion(val text: String, val options: List<String>) {
    SLEEP("잠은 충분히 주무셨나요?", listOf("충분히 잤어요", "조금 부족해요", "많이 부족해요")),
    BODY("오늘 몸 상태는 어떤가요?", listOf("좋아요", "보통이에요", "불편해요")),
    DIZZY("졸리거나 어지럽지는 않나요?", listOf("괜찮아요", "조금 그래요", "졸리거나 어지러워요")),
}

data class ConditionAnswers(
    /** 질문별 선택 번호(0=가장 좋음). 답하지 않은 질문은 없음(null). */
    val answers: Map<ConditionQuestion, Int?>,
    val skipped: Boolean,
) {
    /** 불편하다는 응답이 하나라도 있으면 휴식·출발 미루기를 제안한다. '운전 가능' 판정은 하지 않는다. */
    val suggestRest: Boolean
        get() = !skipped && answers.any { (q, a) ->
            a != null && (a == 2 || (q == ConditionQuestion.DIZZY && a >= 1))
        }

    companion object {
        fun skippedAll() = ConditionAnswers(ConditionQuestion.entries.associateWith { null }, skipped = true)
    }
}

/** 연속 운전 2시간 휴식 안내. 한 주행에서 한 번만 낸다. */
object RestReminder {
    const val CONTINUOUS_LIMIT_SECONDS = 2 * 60 * 60

    fun shouldNotify(previousSeconds: Double, currentSeconds: Double, alreadyShown: Boolean): Boolean =
        !alreadyShown && previousSeconds < CONTINUOUS_LIMIT_SECONDS && currentSeconds >= CONTINUOUS_LIMIT_SECONDS
}
