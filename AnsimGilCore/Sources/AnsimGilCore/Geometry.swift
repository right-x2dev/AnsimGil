import Foundation

/// 경로 위 한 점의 투영 결과.
public struct Projection: Sendable {
    public var alongMeters: Double
    public var distanceMeters: Double
}

public enum TurnDirection: String, Codable, Sendable {
    case left, right, straight, arrive

    public var label: String {
        switch self {
        case .left: "왼쪽으로 가세요"
        case .right: "오른쪽으로 가세요"
        case .straight: "직진하세요"
        case .arrive: "목적지에 도착해요"
        }
    }
}

public struct Maneuver: Hashable, Sendable {
    public var alongMeters: Double
    public var direction: TurnDirection
    public init(alongMeters: Double, direction: TurnDirection) {
        self.alongMeters = alongMeters; self.direction = direction
    }
}

public enum Geometry {
    public static func distance(_ a: DiagramPoint, _ b: DiagramPoint) -> Double { hypot(b.x - a.x, b.y - a.y) }

    /// 각 꼭짓점까지 누적 거리.
    public static func cumulative(_ points: [DiagramPoint]) -> [Double] {
        guard !points.isEmpty else { return [] }
        var out = [Double](repeating: 0, count: points.count)
        for i in 1..<points.count { out[i] = out[i - 1] + distance(points[i - 1], points[i]) }
        return out
    }

    /// 선분 길이의 합.
    public static func length(_ points: [DiagramPoint]) -> Double {
        points.count < 2 ? 0 : cumulative(points).last ?? 0
    }

    /// 경로 시작부터 along m 지점의 좌표.
    public static func point(on points: [DiagramPoint], at along: Double) -> DiagramPoint {
        guard let first = points.first, let last = points.last else { return DiagramPoint(0, 0) }
        if points.count == 1 || along <= 0 { return first }
        let cum = cumulative(points)
        if along >= cum[cum.count - 1] { return last }
        for i in 1..<points.count where along <= cum[i] {
            let segLen = cum[i] - cum[i - 1]
            let t = segLen == 0 ? 0 : (along - cum[i - 1]) / segLen
            let a = points[i - 1], b = points[i]
            return DiagramPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        }
        return last
    }

    /// 점 p에 가장 가까운 경로 위 지점(경로를 따른 거리)과 그 직선거리.
    public static func project(_ points: [DiagramPoint], _ p: DiagramPoint) -> Projection {
        guard let first = points.first else { return Projection(alongMeters: 0, distanceMeters: .greatestFiniteMagnitude) }
        if points.count == 1 { return Projection(alongMeters: 0, distanceMeters: distance(first, p)) }
        let cum = cumulative(points)
        var best = Projection(alongMeters: 0, distanceMeters: .greatestFiniteMagnitude)
        for i in 1..<points.count {
            let a = points[i - 1], b = points[i]
            let dx = b.x - a.x, dy = b.y - a.y
            let len2 = dx * dx + dy * dy
            let t = len2 == 0 ? 0 : max(0, min(1, ((p.x - a.x) * dx + (p.y - a.y) * dy) / len2))
            let qx = a.x + dx * t, qy = a.y + dy * t
            let d = hypot(p.x - qx, p.y - qy)
            if d < best.distanceMeters {
                best = Projection(alongMeters: cum[i - 1] + (cum[i] - cum[i - 1]) * t, distanceMeters: d)
            }
        }
        return best
    }

    /// 경로의 어느 선분이라도 구간 반경 안을 지나면 true.
    public static func passesZone(_ points: [DiagramPoint], center: DiagramPoint, radiusMeters: Double) -> Bool {
        project(points, center).distanceMeters <= radiusMeters
    }

    /// 꺾이는 꼭짓점마다 회전 방향. 마지막에 도착을 붙인다.
    public static func maneuvers(_ points: [DiagramPoint]) -> [Maneuver] {
        guard points.count >= 2 else { return [] }
        let cum = cumulative(points)
        var out: [Maneuver] = []
        if points.count > 2 {
            for i in 1..<(points.count - 1) {
                let ax = points[i].x - points[i - 1].x, ay = points[i].y - points[i - 1].y
                let bx = points[i + 1].x - points[i].x, by = points[i + 1].y - points[i].y
                let cross = ax * by - ay * bx
                if cross > 1e-6 { out.append(Maneuver(alongMeters: cum[i], direction: .left)) }
                else if cross < -1e-6 { out.append(Maneuver(alongMeters: cum[i], direction: .right)) }
            }
        }
        out.append(Maneuver(alongMeters: cum[cum.count - 1], direction: .arrive))
        return out
    }

    /// 현재 진행 거리 이후의 첫 행동.
    public static func nextManeuver(_ maneuvers: [Maneuver], progressMeters: Double) -> Maneuver? {
        maneuvers.first { $0.alongMeters > progressMeters + 0.5 } ?? maneuvers.last
    }

    /// 도로망 위에서 점 p에 가장 가까운 지점. 구간 등록 시 도로 밖을 고르지 않게 한다.
    public static func snapToRoads(_ roads: [[DiagramPoint]], _ p: DiagramPoint) -> (point: DiagramPoint, distance: Double)? {
        var best: (DiagramPoint, Double)?
        for road in roads {
            let proj = project(road, p)
            if best == nil || proj.distanceMeters < best!.1 {
                best = (point(on: road, at: proj.alongMeters), proj.distanceMeters)
            }
        }
        return best.map { (point: $0.0, distance: $0.1) }
    }
}
