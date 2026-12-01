import AnsimGilCore
import SwiftUI

struct CompareView: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var trip: TripController

    var body: some View {
        Screen(title: "경로 비교") {
            if let dest = model.destination {
                Text("\(DemoScenario.home.name) → \(model.destinationName)").font(.agTitle).foregroundStyle(AG.text)
                if let c = model.comparison {
                    content(c)
                } else {
                    Card {
                        Text("\(dest.name)까지 가는 길은 준비 중이에요").font(.agBody).foregroundStyle(AG.text)
                        Text("지금은 병원 가는 길을 안내할 수 있어요.").font(.agSub).foregroundStyle(AG.textSub)
                    }
                    SecondaryButton("목적지 바꾸기") { model.homePath.removeLast() }
                }
            } else {
                Text("목적지를 먼저 골라 주세요").font(.agBody)
            }
        }
    }

    @ViewBuilder
    private func content(_ c: RouteComparison) -> some View {
        let zoneNames = Dictionary(uniqueKeysWithValues: model.data.zones.map { ($0.id, $0.name) })
        switch c.avoidance {
        case .notNeeded:
            RoadDiagram(routes: [DiagramRoute(points: c.baseline.candidate.points, color: AG.routeBase, dashed: false)],
                        zones: model.data.zones, accessibilityText: "기존 경로 그림")
            routeCard(c.baseline, subtitle: c.baseline.passedZoneIds.isEmpty ? "지나는 주의 구간 없음"
                      : "지나는 구간: " + c.baseline.passedZoneIds.compactMap { zoneNames[$0] }.joined(separator: ", ") + " (미리 안내)")
            Card {
                Text("피하도록 설정한 주의 구간이 이 길에 없어요").font(.agBody).foregroundStyle(AG.text)
                SecondaryButton("주의 구간 등록", systemImage: "plus") { model.homePath.append(.zoneEdit(nil)) }
            }
            BigButton("이 길로 가기", systemImage: "car.fill") { go(c.baseline) }
        case let .found(plan, extraMinutes, extraMeters):
            RoadDiagram(routes: [DiagramRoute(points: c.baseline.candidate.points, color: AG.routeBase, dashed: true),
                                 DiagramRoute(points: plan.candidate.points, color: AG.routeDetour, dashed: false)],
                        zones: model.data.zones, accessibilityText: "기존 경로는 점선, 우회 경로는 실선으로 그린 도로 그림")
            routeCard(plan, subtitle: "피하는 구간: " + c.zonesToAvoid.map(\.name).joined(separator: ", "),
                      extra: "기존보다 \(extraMinutes)분 · \(Fmt.distance(extraMeters)) 더 걸려요", highlight: true)
            BigButton("우회 경로로 가기", systemImage: "arrow.triangle.turn.up.right.diamond.fill") { go(plan) }
            routeCard(c.baseline, subtitle: "지나는 구간: " + c.zonesToAvoid.map(\.name).joined(separator: ", ") + " (미리 안내)")
            SecondaryButton("기존 경로로 가기") { go(c.baseline) }
        case .notFound:
            RoadDiagram(routes: [DiagramRoute(points: c.baseline.candidate.points, color: AG.routeBase, dashed: false)],
                        zones: model.data.zones, accessibilityText: "기존 경로 그림")
            CautionCard {
                Text("이 구간을 피하는 경로를 찾지 못했어요").font(.agBody.weight(.bold)).foregroundStyle(AG.caution)
                Text("피할 구간: " + c.zonesToAvoid.map(\.name).joined(separator: ", ")).font(.agSub).foregroundStyle(AG.text)
            }
            routeCard(c.baseline, subtitle: "구간 앞에서 미리 안내해요")
            BigButton("기존 경로로 가기") { go(c.baseline) }
            SecondaryButton("목적지 바꾸기") { model.homePath.removeLast() }
        }
        SecondaryButton("출발 시간·컨디션 확인", systemImage: "clock") { model.homePath.append(.departure) }
    }

    private func routeCard(_ plan: RoutePlan, subtitle: String, extra: String? = nil, highlight: Bool = false) -> some View {
        Card(background: highlight ? AG.primaryContainer : AG.surface, border: highlight ? AG.primary : AG.cardBorder, borderWidth: highlight ? 2.5 : 1.5) {
            Text(plan.kind.title).font(.agTitle).foregroundStyle(AG.text)
            Text("\(plan.minutes)분 · \(Fmt.distance(plan.lengthMeters))").font(.agHeadline).foregroundStyle(AG.text)
            if let extra { Text(extra).font(.agBody.weight(.semibold)).foregroundStyle(AG.text) }
            Text(subtitle).font(.agSub).foregroundStyle(AG.textSub)
        }
        .accessibilityElement(children: .combine)
    }

    private func go(_ plan: RoutePlan) {
        model.chosenPlan = plan
        trip.prepare(plan: plan, zones: model.data.zones, destinationName: model.destinationName)
        model.showDrive = true
    }
}

/// 길안내(모의주행). 탭을 감추고 운전에 필요한 정보만 보여준다. 광고·상품·설정 편집을 넣지 않는다.
struct DriveView: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var trip: TripController
    @EnvironmentObject var audio: AudioService
    @State private var confirmExit = false
    @State private var showTools = false
    @State private var toolMessage: String?

    var body: some View {
        let s = trip.snap
        Group {
            if s.state == .arrived {
                ArrivalView()
            } else if let plan = s.plan, s.state != .idle {
                driving(s, plan)
            } else {
                VStack(spacing: 16) {
                    Text("준비된 주행이 없어요").font(.agTitle)
                    BigButton("홈으로") { model.showDrive = false }
                }
                .padding(AG.pad)
            }
        }
        .background(AG.background.ignoresSafeArea())
    }

    private func driving(_ s: TripSnapshot, _ plan: RoutePlan) -> some View {
        let maneuver = s.nextManeuver
        let toManeuver = max(0, (maneuver?.alongMeters ?? s.length) - s.progressMeters)
        let direction = maneuver?.direction ?? .arrive
        let action = direction == .arrive ? "\(Fmt.distance(toManeuver)) 앞 목적지" : "\(Fmt.distance(toManeuver)) 앞\n\(direction.label)"
        let cue = s.lastCue
        let cueVisible = cue != nil && cue?.sessionId == s.sessionId && (s.lastCueAlong.map { s.progressMeters <= $0 + 60 } ?? false)

        return ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                OriginTag(text: plan.kind.title)

                HStack(spacing: 16) {
                    BigArrow(direction: direction, size: 100)
                    Text(action).font(.agHeadline).minimumScaleFactor(0.7)
                }
                .foregroundStyle(AG.onPrimary)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
                .background(AG.primary, in: RoundedRectangle(cornerRadius: 28, style: .continuous))
                .accessibilityElement(children: .combine)
                .accessibilityLabel(action.replacingOccurrences(of: "\n", with: " "))

                VStack(alignment: .leading, spacing: 2) {
                    Text("남은 거리 \(Fmt.distance(s.remainingMeters)) · 약 \(Fmt.minutes(s.remainingSeconds))").font(.agBody.weight(.semibold))
                    if let start = s.startedAt {
                        Text("도착 예정 \(start.addingTimeInterval(s.totalSeconds).agTime)").font(.agSub).foregroundStyle(AG.textSub)
                    }
                }
                .foregroundStyle(AG.text)

                if cueVisible, let cue {
                    if cue.isZone {
                        CautionCard { cueContent(cue, icon: "exclamationmark.triangle.fill") }
                            .accessibilityAddTraits(.updatesFrequently)
                    } else {
                        Card(background: AG.warm, border: AG.cardBorder, borderWidth: 2) { cueContent(cue, icon: "eye.fill") }
                    }
                } else if plan.kind == .avoidance && !plan.avoidedZoneIds.isEmpty {
                    Card { Text("등록한 구간을 피해 가는 길이에요").font(.agBody) }
                }

                if s.restNoticeShown {
                    Card(background: AG.primaryContainer, border: AG.primaryContainer) {
                        Text("두 시간 동안 운전했어요").font(.agTitle)
                        Text("안전한 곳에 멈춘 뒤 쉬어 가세요.").font(.agBody)
                    }
                }

                RoadDiagram(routes: [DiagramRoute(points: plan.candidate.points,
                                                  color: plan.kind == .avoidance ? AG.routeDetour : AG.routeBase,
                                                  dashed: false)],
                            zones: model.data.zones.filter { plan.passedZoneIds.contains($0.id) },
                            carPosition: Geometry.point(on: plan.candidate.points, at: s.progressMeters),
                            height: 150, accessibilityText: "현재 위치 그림. \(Fmt.distance(s.remainingMeters)) 남았어요")

                controls(s)

                Text("재생 속도 \(s.speed)배 (더보기 → 설정에서 바꿀 수 있어요)").font(.agSub).foregroundStyle(AG.textSub)
                Button(showTools ? "빠른 이동 닫기" : "빠른 이동") { showTools.toggle() }
                    .font(.agSub).frame(minHeight: AG.minTouch)
                if showTools { tools(s) }
            }
            .padding(.horizontal, AG.pad)
            .padding(.vertical, 12)
        }
        .confirmationDialog("길안내를 끝낼까요?", isPresented: $confirmExit, titleVisibility: .visible) {
            Button("주행 종료", role: .destructive) { trip.cancel() }
            Button("계속하기", role: .cancel) {}
        } message: {
            Text("지금까지의 기록은 '종료한 주행'으로 남아요.")
        }
    }

    private func cueContent(_ cue: GuidanceCue, icon: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Label(cue.targetName, systemImage: icon).font(.agBody.weight(.bold)).foregroundStyle(cue.isZone ? AG.caution : AG.text)
            Text(cue.text).font(.agHeadline).foregroundStyle(AG.text).fixedSize(horizontal: false, vertical: true)
            if let sp = audio.speaking, sp.key == cue.key {
                Text("\(sp.sourceLabel) 재생 중").font(.agSub).foregroundStyle(AG.textSub)
            }
        }
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private func controls(_ s: TripSnapshot) -> some View {
        switch s.state {
        case .ready:
            BigButton("출발하기", systemImage: "play.fill") { trip.start() }
            SecondaryButton("돌아가기") { trip.clear(); model.showDrive = false }
        case .running:
            HStack(spacing: 10) {
                SecondaryButton("잠시 멈춤", systemImage: "pause.fill") { trip.pause() }
                SecondaryButton("주행 종료", systemImage: "stop.fill") { trip.pause(); confirmExit = true }
            }
        case .paused:
            Text("멈춘 상태예요. 위치와 안내가 진행되지 않아요.").font(.agBody)
            BigButton("다시 출발", systemImage: "play.fill") { trip.resume() }
            SecondaryButton("주행 종료") { confirmExit = true }
        case .cancelled:
            Text("주행을 종료했어요").font(.agTitle)
            BigButton("처음부터 다시") { trip.restart() }
            SecondaryButton("홈으로") { trip.clear(); model.showDrive = false; model.homePath = [] }
        case .arrived, .idle:
            EmptyView()
        }
        if s.state == .running || s.state == .paused {
            SecondaryButton("처음부터 다시", systemImage: "arrow.counterclockwise") { trip.restart() }
        }
    }

    private func tools(_ s: TripSnapshot) -> some View {
        let active = TripStateMachine.isActive(s.state)
        return Card {
            SecondaryButton("다음 안내 지점 직전으로 이동", enabled: active) {
                toolMessage = trip.jumpToNextCue() ? "다음 안내 지점 바로 앞으로 옮겼어요" : "이 경로에서 남은 안내가 없어요"
            }
            SecondaryButton("주의 구간 바로 앞으로 건너뛰기", enabled: active) {
                toolMessage = trip.skipAheadPastCues() ? "구간 150m 앞으로 건너뛰었어요. 지나친 안내는 생략돼요" : "이 경로에서 건너뛸 주의 구간이 없어요"
            }
            SecondaryButton("연속 운전 2시간 직전으로 가정", enabled: active) {
                toolMessage = trip.simulateNearTwoHours() ? "연속 운전 1시간 59분 50초로 맞췄어요" : "이미 휴식 안내가 나왔거나 주행 중이 아니에요"
            }
            Text("주의 구간 \(s.zoneTargetCount)곳 · 회전 안내 지점 \(s.turnTargetCount)곳 · 지금까지 안내 \(s.cueHistory.count)회").font(.agSub)
            if let toolMessage { Text(toolMessage).font(.agSub).foregroundStyle(AG.primary) }
        }
    }
}

struct ArrivalView: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var trip: TripController

    var body: some View {
        let s = trip.snap
        ScrollViewReader { proxy in
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Image(systemName: "checkmark.circle.fill").font(.system(size: 64)).foregroundStyle(AG.primary).accessibilityHidden(true)
                Text("\(s.destinationName)에 도착했어요").font(.agHuge).foregroundStyle(AG.text)
                if let plan = s.plan {
                    Card {
                        StatRow(label: "선택한 길", value: plan.kind.title)
                        StatRow(label: "거리", value: Fmt.distance(plan.lengthMeters))
                        StatRow(label: "걸린 시간", value: "\(plan.minutes)분")
                        StatRow(label: "주의 구간 안내", value: "\(s.cueHistory.filter(\.isZone).count)회")
                        StatRow(label: "회전·도착 안내", value: "\(s.cueHistory.filter { !$0.isZone }.count)회")
                        if !plan.avoidedZoneIds.isEmpty {
                            let names = model.data.zones.filter { plan.avoidedZoneIds.contains($0.id) }.map(\.name)
                            StatRow(label: "피한 구간", value: names.joined(separator: ", "))
                        }
                        Text(s.savedRecordId != nil ? "내 기록에 저장했어요" : "기록을 저장하지 못했어요")
                            .font(.agSub).foregroundStyle(s.savedRecordId != nil ? AG.textSub : AG.error)
                    }
                    PlanSharePanel(plan: plan, destinationName: s.destinationName)
                        .id("share")
                }
                BigButton("홈으로", systemImage: "house.fill") {
                    trip.clear()
                    model.showDrive = false
                    model.homePath = []
                }
                SecondaryButton("내 기록 보기") {
                    trip.clear()
                    model.showDrive = false
                    model.homePath = []
                    model.tab = .history
                }
            }
            .padding(AG.pad)
        }
        .task {
            // 자동 시연: 잠시 요약을 보여준 뒤 공유 카드로 내려간다.
            guard model.demoShare else { return }
            try? await Task.sleep(nanoseconds: 2_000_000_000)
            withAnimation(.easeInOut(duration: 0.8)) { proxy.scrollTo("share", anchor: .top) }
        }
        }
    }
}

/// 이동 계획 공유. 기본값은 모두 꺼짐. 미리보기와 실제 공유가 같은 함수(ShareComposer)를 쓴다.
struct PlanSharePanel: View {
    @EnvironmentObject var model: AppModel
    let plan: RoutePlan
    let destinationName: String
    @State private var sel = ShareSelection()

    var body: some View {
        let ids = plan.kind == .avoidance ? plan.avoidedZoneIds : plan.passedZoneIds
        let zones = model.data.zones.filter { ids.contains($0.id) }.map { (name: $0.name, reason: $0.reasonText) }
        let payload = ShareComposer.compose(sel, plan: PlanShareSource(routeKind: plan.kind, destinationName: destinationName, zones: zones), report: nil)
        Card {
            Text("가족에게 이동 계획 알리기").font(.agTitle)
            Text("보낼 내용을 직접 고르세요. 처음엔 모두 꺼져 있어요.").font(.agSub).foregroundStyle(AG.textSub)
            LabeledToggle(title: "어떤 길로 가기로 했는지", isOn: $sel.routeChoice)
            LabeledToggle(title: "목적지 이름", isOn: $sel.destinationName)
            LabeledToggle(title: "구간 이름", isOn: $sel.zoneNames)
            LabeledToggle(title: "주의하는 이유", isOn: $sel.zoneReasons)
            ShareBox(payload: payload)
        }
        .task {
            // 자동 시연: 두 항목을 차례로 켜서 미리보기 문장을 보여준다.
            guard model.demoShare else { return }
            try? await Task.sleep(nanoseconds: 3_000_000_000)
            withAnimation { sel.routeChoice = true }
            try? await Task.sleep(nanoseconds: 700_000_000)
            withAnimation { sel.destinationName = true }
        }
    }
}

struct ShareBox: View {
    let payload: SharePayload?

    var body: some View {
        if let payload {
            Text("미리보기").font(.agSub.weight(.bold)).foregroundStyle(AG.textSub)
            Text(payload.text).font(.agBody).foregroundStyle(AG.text)
                .padding(14).frame(maxWidth: .infinity, alignment: .leading)
                .background(AG.background, in: RoundedRectangle(cornerRadius: 14))
            Text("보낸 내용은 앱에서 되돌릴 수 없어요. 받을 사람은 다음 화면에서 직접 고르세요.").font(.agSub).foregroundStyle(AG.textSub)
            ShareLink(item: payload.text) {
                Label("공유하기", systemImage: "square.and.arrow.up")
                    .font(.agBody.weight(.bold))
                    .frame(maxWidth: .infinity, minHeight: AG.buttonHeight)
                    .foregroundStyle(AG.onPrimary)
                    .background(AG.primary, in: RoundedRectangle(cornerRadius: AG.radius, style: .continuous))
            }
        } else {
            Text("공유할 내용을 선택해 주세요").font(.agBody).foregroundStyle(AG.textSub)
            BigButton("공유하기", enabled: false) {}
        }
    }
}
