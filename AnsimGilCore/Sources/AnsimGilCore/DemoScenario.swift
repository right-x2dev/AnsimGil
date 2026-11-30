import Foundation

/// 고정 시연 시나리오. 실제 병원·도로가 아닌 가상 도로망이며 단위는 m(도식 좌표)다.
/// 화면의 경로선, 통과 판정, 안내, 도착 요약이 모두 이 원본을 참조한다.
public enum DemoScenario {
    public static let provider = "fixture"
    public static let version = 1

    public static let home = Place(id: "place_home", name: "우리 집", kind: .home, point: DiagramPoint(0, 0), origin: .fixture)
    public static let hospital = Place(id: "place_hospital", name: "예시 병원", kind: .hospital, point: DiagramPoint(8200, 0), origin: .fixture)
    public static let market = Place(id: "place_market", name: "예시 시장", kind: .market, point: DiagramPoint(3000, -1500), origin: .fixture)

    public static let places: [Place] = [hospital, market, home]

    /// 등록 화면에서 고를 수 있는 예시 위치(J01). 저장은 사용자가 직접 한다.
    public static let j01Point = DiagramPoint(6000, 0)
    public static let j01Name = "병원 앞 교차로"

    public static let r01 = RouteCandidate(
        id: "R01", provider: provider, fromPlaceId: home.id, toPlaceId: hospital.id,
        points: [DiagramPoint(0, 0), DiagramPoint(3000, 0), DiagramPoint(6000, 0), DiagramPoint(8200, 0)],
        scenarioMinutes: 18, origin: .fixture
    )

    public static let r02 = RouteCandidate(
        id: "R02", provider: provider, fromPlaceId: home.id, toPlaceId: hospital.id,
        points: [
            DiagramPoint(0, 0), DiagramPoint(3000, 0), DiagramPoint(3000, 650),
            DiagramPoint(7400, 650), DiagramPoint(7400, 0), DiagramPoint(8200, 0),
        ],
        scenarioMinutes: 24, origin: .fixture
    )

    /// 시장으로 가는 짧은 도로(도식 표시용). 경로 자료는 없다.
    public static let marketSpur: [DiagramPoint] = [DiagramPoint(3000, 0), DiagramPoint(3000, -1500)]

    /// 도식에 그릴 전체 도로 선분.
    public static let roadPolylines: [[DiagramPoint]] = [r01.points, r02.points, marketSpur]

    public static func place(_ id: String) -> Place? { places.first { $0.id == id } }

    /// 목적지별 경로 후보. 경로 자료는 병원만 있다.
    public static func candidates(to placeId: String) -> [RouteCandidate] {
        placeId == hospital.id ? [r01, r02] : []
    }
}
