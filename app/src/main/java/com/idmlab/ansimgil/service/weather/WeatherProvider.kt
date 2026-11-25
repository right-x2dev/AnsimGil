package com.idmlab.ansimgil.service.weather

import com.idmlab.ansimgil.domain.AppClock
import com.idmlab.ansimgil.domain.WeatherInfo
import java.time.LocalDate
import java.time.LocalTime

/** 날씨 자료. 자료가 없거나 오래됐으면 Unavailable로 두고 맑음으로 채우지 않는다. */
sealed interface WeatherResult {
    data class Available(val info: WeatherInfo) : WeatherResult
    data class Unavailable(val reason: String) : WeatherResult
}

/** 예시·실제 날씨를 같은 인터페이스로 제공한다. */
interface WeatherProvider {
    val isExample: Boolean
    suspend fun forecast(date: LocalDate): WeatherResult
}

/**
 * 예시 날씨 제공자. 네트워크 없이 시연한다. 화면에는 반드시 '예시 날씨'로 표시한다.
 * 일출·일몰 시각은 서울의 11월 말 무렵을 참고한 고정 예시 값이며 실제 관측값이 아니다.
 */
class ExampleWeatherProvider(private val clock: AppClock) : WeatherProvider {
    override val isExample: Boolean = true

    override suspend fun forecast(date: LocalDate): WeatherResult {
        val zone = clock.zone
        return WeatherResult.Available(
            WeatherInfo(
                sunrise = date.atTime(LocalTime.of(7, 20)).atZone(zone).toInstant(),
                sunset = date.atTime(LocalTime.of(17, 15)).atZone(zone).toInstant(),
                precipitationHours = listOf(
                    date.atTime(LocalTime.of(19, 0)).atZone(zone).toInstant(),
                    date.atTime(LocalTime.of(20, 0)).atZone(zone).toInstant(),
                ),
                observedAt = clock.now(),
                isExample = true,
            ),
        )
    }
}

// P2: 실제 날씨 제공자는 비용·이용 조건을 설명하고 결정받은 뒤 같은 인터페이스로 추가한다.
