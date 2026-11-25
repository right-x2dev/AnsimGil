package com.idmlab.ansimgil.domain

/**
 * 고정 시연 시나리오(명세 6장). 실제 병원·도로가 아닌 가상 도로망이며 단위는 m(도식 좌표)다.
 * 화면의 경로선, 통과 판정, 안내, 도착 요약이 모두 이 원본을 참조한다.
 */
object DemoScenario {
    const val PROVIDER = "fixture"
    const val VERSION = 1

    val HOME = Place("place_home", "우리 집", PlaceKind.HOME, DiagramPoint(0.0, 0.0), DataOrigin.FIXTURE)
    val HOSPITAL = Place("place_hospital", "예시 병원", PlaceKind.HOSPITAL, DiagramPoint(8200.0, 0.0), DataOrigin.FIXTURE)
    val MARKET = Place("place_market", "예시 시장", PlaceKind.MARKET, DiagramPoint(3000.0, -1500.0), DataOrigin.FIXTURE)

    val places: List<Place> = listOf(HOSPITAL, MARKET, HOME)

    /** 등록 화면에서 고를 수 있는 예시 위치(J01). 저장은 사용자가 직접 한다. */
    val J01_POINT = DiagramPoint(6000.0, 0.0)
    const val J01_NAME = "병원 앞 교차로"

    val R01 = RouteCandidate(
        id = "R01",
        provider = PROVIDER,
        fromPlaceId = HOME.id,
        toPlaceId = HOSPITAL.id,
        points = listOf(
            DiagramPoint(0.0, 0.0),
            DiagramPoint(3000.0, 0.0),
            DiagramPoint(6000.0, 0.0),
            DiagramPoint(8200.0, 0.0),
        ),
        scenarioMinutes = 18,
        origin = DataOrigin.FIXTURE,
    )

    val R02 = RouteCandidate(
        id = "R02",
        provider = PROVIDER,
        fromPlaceId = HOME.id,
        toPlaceId = HOSPITAL.id,
        points = listOf(
            DiagramPoint(0.0, 0.0),
            DiagramPoint(3000.0, 0.0),
            DiagramPoint(3000.0, 650.0),
            DiagramPoint(7400.0, 650.0),
            DiagramPoint(7400.0, 0.0),
            DiagramPoint(8200.0, 0.0),
        ),
        scenarioMinutes = 24,
        origin = DataOrigin.FIXTURE,
    )

    /** 시장으로 가는 짧은 도로(도식 표시용). 경로 자료는 없다. */
    val marketSpur: List<DiagramPoint> = listOf(DiagramPoint(3000.0, 0.0), DiagramPoint(3000.0, -1500.0))

    /** 도식에 그릴 전체 도로 선분. */
    val roadPolylines: List<List<DiagramPoint>> = listOf(R01.points, R02.points, marketSpur)

    fun place(id: String): Place? = places.firstOrNull { it.id == id }
}
