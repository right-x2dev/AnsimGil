package com.idmlab.ansimgil.service.route

import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.RouteCandidate

/**
 * 경로 후보 제공자. 실제 경로 제공자(P2)는 같은 인터페이스로 추가한다.
 * 실제 제공자가 실패해도 예시 경로로 몰래 바꾸지 않는다.
 */
interface RouteProvider {
    val name: String
    suspend fun candidates(fromPlaceId: String, toPlaceId: String): RouteResult
}

sealed interface RouteResult {
    data class Success(val candidates: List<RouteCandidate>) : RouteResult
    data class NoRouteData(val message: String) : RouteResult
    data class Failure(val message: String) : RouteResult
}

/** 앱에 포함한 시연 경로(R01, R02). 네트워크·키 없이 동작한다. */
class FixtureRouteProvider : RouteProvider {
    override val name: String = DemoScenario.PROVIDER

    override suspend fun candidates(fromPlaceId: String, toPlaceId: String): RouteResult {
        val all = listOf(DemoScenario.R01, DemoScenario.R02)
            .filter { it.fromPlaceId == fromPlaceId && it.toPlaceId == toPlaceId }
        return if (all.isEmpty()) {
            RouteResult.NoRouteData("이 목적지는 아직 예시 경로가 없어요")
        } else {
            RouteResult.Success(all)
        }
    }
}
