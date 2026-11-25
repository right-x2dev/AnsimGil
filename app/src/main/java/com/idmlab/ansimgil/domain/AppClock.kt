package com.idmlab.ansimgil.domain

import java.time.Instant
import java.time.ZoneId

/** 실제 시계와 시연 시계를 분리한다. 한국 시연 자료는 Asia/Seoul로 고정한다. */
interface AppClock {
    fun now(): Instant
    val zone: ZoneId
}

class SystemAppClock(override val zone: ZoneId = SEOUL) : AppClock {
    override fun now(): Instant = Instant.now()

    companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}

/** 시험·시연용 고정 시계. */
class FixedAppClock(private var instant: Instant, override val zone: ZoneId = SystemAppClock.SEOUL) : AppClock {
    override fun now(): Instant = instant
    fun set(value: Instant) {
        instant = value
    }
}
