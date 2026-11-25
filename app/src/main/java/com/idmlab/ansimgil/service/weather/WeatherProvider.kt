package com.idmlab.ansimgil.service.weather

import java.time.Instant

/** 날씨 자료. 자료가 없거나 오래됐으면 Unavailable로 두고 맑음으로 채우지 않는다. */
sealed interface WeatherResult {
    data class Available(
        val sunset: Instant,
        val precipitationHours: List<Instant>,
        val observedAt: Instant,
        val isExample: Boolean,
    ) : WeatherResult

    data class Unavailable(val reason: String) : WeatherResult
}

interface WeatherProvider {
    val isExample: Boolean
    suspend fun forecast(date: java.time.LocalDate): WeatherResult
}

// P1에서 예시 날씨 제공자(ExampleWeatherProvider), P2에서 실제 제공자를 같은 인터페이스로 추가한다.
