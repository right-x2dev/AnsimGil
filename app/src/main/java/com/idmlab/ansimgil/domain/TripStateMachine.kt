package com.idmlab.ansimgil.domain

/**
 * 모의주행 상태 전이. idle → ready → running ↔ paused → arrived | cancelled.
 * 끝난 주행은 재개하지 않고 새 주행(새 sessionId)으로 만든다.
 */
object TripStateMachine {
    private val allowed: Map<TripState, Set<TripState>> = mapOf(
        TripState.IDLE to setOf(TripState.READY),
        TripState.READY to setOf(TripState.RUNNING, TripState.CANCELLED, TripState.READY),
        TripState.RUNNING to setOf(TripState.PAUSED, TripState.ARRIVED, TripState.CANCELLED),
        TripState.PAUSED to setOf(TripState.RUNNING, TripState.CANCELLED),
        TripState.ARRIVED to setOf(TripState.READY, TripState.IDLE),
        TripState.CANCELLED to setOf(TripState.READY, TripState.IDLE),
    )

    fun canMove(from: TripState, to: TripState): Boolean = allowed[from]?.contains(to) == true

    fun isActive(state: TripState): Boolean = state == TripState.RUNNING || state == TripState.PAUSED

    fun isFinished(state: TripState): Boolean = state == TripState.ARRIVED || state == TripState.CANCELLED
}

/** 시나리오 시간과 경로 길이로 진행률을 계산한다. 화면의 남은 거리·도착 예정·화살표가 같은 값을 쓴다. */
object SimulationMath {
    fun progressMeters(scenarioElapsedSeconds: Double, totalScenarioSeconds: Double, lengthMeters: Double): Double {
        if (totalScenarioSeconds <= 0.0 || lengthMeters <= 0.0) return 0.0
        val ratio = (scenarioElapsedSeconds / totalScenarioSeconds).coerceIn(0.0, 1.0)
        return ratio * lengthMeters
    }

    fun elapsedForProgress(progressMeters: Double, totalScenarioSeconds: Double, lengthMeters: Double): Double {
        if (lengthMeters <= 0.0) return 0.0
        return (progressMeters / lengthMeters).coerceIn(0.0, 1.0) * totalScenarioSeconds
    }
}
