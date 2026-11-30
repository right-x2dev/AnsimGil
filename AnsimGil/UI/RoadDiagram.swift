import AnsimGilCore
import SwiftUI

struct DiagramRoute {
    var points: [DiagramPoint]
    var color: Color
    var dashed: Bool
}

/// 앱에 들어 있는 가상 도로 그림. 네트워크와 지도 키 없이 그린다. y가 북쪽(위)이다.
struct RoadDiagram: View {
    var routes: [DiagramRoute] = []
    var zones: [CautionZone] = []
    var highlightZoneId: String?
    var draftPoint: DiagramPoint?
    var carPosition: DiagramPoint?
    var showPlaces = true
    var height: CGFloat = 220
    var accessibilityText: String
    /// 그림을 누르면 도식 좌표로 알려준다(구간 위치 고르기).
    var onTap: ((DiagramPoint) -> Void)?

    private let minX = -400.0, maxX = 8600.0, minY = -1800.0, maxY = 1000.0

    var body: some View {
        GeometryReader { geo in
            let size = geo.size
            Canvas { ctx, _ in
                for road in DemoScenario.roadPolylines {
                    ctx.stroke(path(road, size), with: .color(AG.road), style: StrokeStyle(lineWidth: 14, lineCap: .round, lineJoin: .round))
                }
                for r in routes {
                    ctx.stroke(path(r.points, size), with: .color(r.color),
                               style: StrokeStyle(lineWidth: 6, lineCap: .round, lineJoin: .round, dash: r.dashed ? [10, 8] : []))
                }
                for z in zones {
                    let c = map(z.point, size)
                    let rr = max(10, z.radiusMeters * scale(size))
                    let rect = CGRect(x: c.x - rr, y: c.y - rr, width: rr * 2, height: rr * 2)
                    let strong = z.id == highlightZoneId
                    ctx.fill(Path(ellipseIn: rect), with: .color(AG.cautionContainer.opacity(0.9)))
                    ctx.stroke(Path(ellipseIn: rect), with: .color(AG.cautionBorder), lineWidth: strong ? 4 : 2.5)
                    ctx.draw(Text("!").font(.headline.weight(.black)).foregroundColor(AG.caution), at: c)
                }
                if let d = draftPoint {
                    let c = map(d, size)
                    let rect = CGRect(x: c.x - 14, y: c.y - 14, width: 28, height: 28)
                    ctx.stroke(Path(ellipseIn: rect), with: .color(AG.cautionBorder), style: StrokeStyle(lineWidth: 3, dash: [4, 3]))
                }
                if showPlaces {
                    for p in DemoScenario.places {
                        let c = map(p.point, size)
                        ctx.fill(Path(ellipseIn: CGRect(x: c.x - 7, y: c.y - 7, width: 14, height: 14)), with: .color(AG.text))
                        let label = ctx.resolve(Text(p.name).font(.caption.weight(.semibold)).foregroundColor(AG.text))
                        let half = label.measure(in: size).width / 2 + 6
                        let below = p.point.y <= 0
                        // 그림 가장자리에서 이름이 잘리지 않게 안쪽으로 당긴다.
                        let x = min(max(c.x, half), size.width - half)
                        ctx.draw(label, at: CGPoint(x: x, y: c.y + (below ? 18 : -18)))
                    }
                }
                if let car = carPosition {
                    let c = map(car, size)
                    ctx.fill(Path(ellipseIn: CGRect(x: c.x - 11, y: c.y - 11, width: 22, height: 22)), with: .color(AG.primary))
                    ctx.stroke(Path(ellipseIn: CGRect(x: c.x - 11, y: c.y - 11, width: 22, height: 22)), with: .color(.white), lineWidth: 3)
                }
            }
            .contentShape(Rectangle())
            .gesture(SpatialTapGesture().onEnded { v in
                onTap?(unmap(v.location, size))
            }, including: onTap == nil ? .none : .all)
        }
        .frame(height: height)
        .background(AG.mapBackground, in: RoundedRectangle(cornerRadius: AG.radius, style: .continuous))
        .clipShape(RoundedRectangle(cornerRadius: AG.radius, style: .continuous))
        .accessibilityElement()
        .accessibilityLabel(accessibilityText)
    }

    private func scale(_ size: CGSize) -> Double {
        min(size.width / (maxX - minX), size.height / (maxY - minY))
    }

    private func offset(_ size: CGSize) -> CGPoint {
        let s = scale(size)
        return CGPoint(x: (size.width - (maxX - minX) * s) / 2, y: (size.height - (maxY - minY) * s) / 2)
    }

    private func map(_ p: DiagramPoint, _ size: CGSize) -> CGPoint {
        let s = scale(size), o = offset(size)
        return CGPoint(x: o.x + (p.x - minX) * s, y: o.y + (maxY - p.y) * s)
    }

    private func unmap(_ p: CGPoint, _ size: CGSize) -> DiagramPoint {
        let s = scale(size), o = offset(size)
        return DiagramPoint((p.x - o.x) / s + minX, maxY - (p.y - o.y) / s)
    }

    private func path(_ pts: [DiagramPoint], _ size: CGSize) -> Path {
        var path = Path()
        guard let first = pts.first else { return path }
        path.move(to: map(first, size))
        for p in pts.dropFirst() { path.addLine(to: map(p, size)) }
        return path
    }
}

/// 큰 화살표. 지도 대신 다음 행동만 단순하게 보여준다.
struct BigArrow: View {
    let direction: TurnDirection
    var size: CGFloat = 110

    var body: some View {
        Image(systemName: symbol)
            .resizable()
            .scaledToFit()
            .fontWeight(.black)
            .frame(width: size, height: size)
            .accessibilityHidden(true)
    }

    private var symbol: String {
        switch direction {
        case .left: "arrow.turn.up.left"
        case .right: "arrow.turn.up.right"
        case .straight: "arrow.up"
        case .arrive: "flag.checkered"
        }
    }
}
