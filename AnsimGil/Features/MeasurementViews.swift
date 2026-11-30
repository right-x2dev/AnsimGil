import AnsimGilCore
import SwiftUI

/// 내 기록 화면의 '실제 운전 기록'(노션 2번 1항: 운전습관 측정, 첫 한 달 개인 기준선).
struct MeasurementSection: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var measurement: MeasurementController
    @Environment(\.openURL) private var openURL
    @State private var showAll = false

    var body: some View {
        let trips = model.data.measuredTrips
        SectionTitle("실제 운전 기록")
        controlCard
        if let live = measurement.live { liveCard(live) }
        ForEach(model.pendingConfirmations) { t in confirmCard(t) }
        baselineCard(MeasuredStats.baseline(trips, now: Date()))
        if !trips.isEmpty {
            Text("주행별 기록").font(.agBody.weight(.bold)).padding(.top, 4)
            ForEach(showAll ? trips : Array(trips.prefix(5))) { t in tripCard(t) }
            if trips.count > 5 {
                Button(showAll ? "접기" : "모두 보기 (\(trips.count)회)") { showAll.toggle() }
                    .font(.agBody).frame(minHeight: AG.minTouch)
            }
        }
    }

    private var controlCard: some View {
        Card {
            LabeledToggle(title: "운전 기록 켜기", detail: "앱을 켜 둔 동안 급가속·급감속과 야간 주행을 기록해요",
                          isOn: Binding(get: { model.data.measurementEnabled }, set: { measurement.setEnabled($0) }))
            Text("· 휴대폰을 거치대에 두고 앱 화면을 켜 둔 동안만 기록해요. 화면이 꺼지거나 다른 앱으로 가면 그동안은 빠져요.\n· 위치는 이 휴대폰 안에서 속도 계산에만 쓰고, 저장하거나 밖으로 보내지 않아요.\n· 운전 중에는 앱을 만지지 마세요. 주행이 끝나면 직접 운전했는지 물어볼게요.")
                .font(.agSub).foregroundStyle(AG.textSub)
            if model.data.measurementEnabled {
                switch measurement.permission {
                case .denied, .restricted:
                    CautionCard {
                        Text("위치 사용이 꺼져 있어 기록할 수 없어요").font(.agBody.weight(.bold))
                        SecondaryButton("설정에서 위치 허용하기") {
                            if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                        }
                    }
                case .notAsked:
                    Text("위치 허용을 기다리는 중이에요").font(.agSub).foregroundStyle(AG.textSub)
                case .allowed:
                    if !measurement.preciseLocation {
                        Text("'정확한 위치'가 꺼져 있어 속도를 잴 수 없어요. 설정 → 안심길 → 위치에서 정확한 위치를 켜 주세요.")
                            .font(.agSub).foregroundStyle(AG.caution)
                    } else if measurement.live == nil {
                        Label("주행을 기다리는 중이에요 (시속 10km 이상 15초)", systemImage: "antenna.radiowaves.left.and.right")
                            .font(.agSub).foregroundStyle(AG.primary)
                    }
                }
            }
            if let s = measurement.lastSignal {
                Text("마지막 위치 신호: 시속 \(s.speed >= 0 ? "\(Int(s.speed * 3.6))km" : "알 수 없음") · 정확도 \(s.accuracy >= 0 ? "\(Int(s.accuracy))m" : "알 수 없음") · \(Int(s.age))초 전")
                    .font(.caption).foregroundStyle(AG.textSub)
            }
            if let msg = measurement.lastMessage { Text(msg).font(.agSub).foregroundStyle(AG.primary) }
            SecondaryButton("샘플 주행으로 시험해 보기", systemImage: "play.circle") { measurement.replaySample() }
            Text("앱에 들어 있는 시험용 주행 자료를 같은 규칙으로 계산해요. 점수·비교에는 쓰지 않아요.").font(.caption).foregroundStyle(AG.textSub)
        }
    }

    private func liveCard(_ l: DrivingRecorder.Live) -> some View {
        Card(background: AG.primaryContainer, border: AG.primary, borderWidth: 2) {
            Label("주행 기록 중", systemImage: "record.circle").font(.agTitle).foregroundStyle(AG.text)
            StatRow(label: "거리", value: Fmt.distance(l.distanceMeters))
            StatRow(label: "지금 속도", value: "시속 \(Int(l.speed * 3.6))km")
            StatRow(label: "급가속 · 급감속", value: "\(l.hardAccel)회 · \(l.hardBrake)회")
            Text("시속 3km 미만으로 3분 머물면 주행이 끝난 것으로 봐요.").font(.agSub).foregroundStyle(AG.textSub)
        }
        .accessibilityElement(children: .combine)
    }

    private func confirmCard(_ t: MeasuredTrip) -> some View {
        CautionCard {
            Text("직접 운전하셨나요?").font(.agTitle).foregroundStyle(AG.caution)
            Text("\(t.start.agDate) \(t.start.agTime) · \(Fmt.distance(t.distanceMeters)) · \(Fmt.minutes(t.duration))").font(.agBody)
            Text("동승하거나 버스·택시로 이동한 기록은 내 운전습관에서 빼요.").font(.agSub).foregroundStyle(AG.textSub)
            BigButton("직접 운전했어요") { model.confirmDriver(t.id, true) }
            SecondaryButton("동승·대중교통이었어요") { model.confirmDriver(t.id, false) }
        }
    }

    @ViewBuilder
    private func baselineCard(_ state: MeasuredStats.BaselineState) -> some View {
        switch state {
        case .none:
            Card {
                Text("개인 기준선").font(.agBody.weight(.bold))
                Text("기록을 모으는 중이에요. 직접 운전한 첫 기록부터 30일이 나의 기준선이 돼요.").font(.agSub).foregroundStyle(AG.textSub)
            }
        case let .collecting(day, base):
            Card {
                Text("개인 기준선 모으는 중 (\(day)일째 / 30일)").font(.agBody.weight(.bold))
                ProgressView(value: Double(min(day, 30)), total: 30).tint(AG.primary)
                StatRow(label: "지금까지 주행", value: Fmt.km(base.distanceKm))
                StatRow(label: "급가속 · 급감속", value: "\(base.hardAccelCount)회 · \(base.hardBrakeCount)회")
                StatRow(label: "100km당", value: "\(Fmt.num(base.per100Km(base.hardAccelCount)))회 · \(Fmt.num(base.per100Km(base.hardBrakeCount)))회")
                StatRow(label: "야간 주행 비율", value: base.nightRatio.map { Fmt.pct($0 * 100) } ?? "-")
                Text("30일이 지나면 최근 30일과 비교해 다른 사람이 아닌 '평소의 나'와 달라진 점을 보여줘요.").font(.agSub).foregroundStyle(AG.textSub)
            }
        case let .compared(c):
            OriginTag(text: "실제 기록 · 직접 운전한 주행만")
            ComparisonCard(comparison: c)
        }
    }

    private func tripCard(_ t: MeasuredTrip) -> some View {
        Card {
            HStack {
                Text("\(t.start.agDate) \(t.start.agTime)").font(.agBody.weight(.bold))
                Spacer()
                Text(tag(t)).font(.agSub.weight(.semibold)).foregroundStyle(AG.textSub)
            }
            Text("\(Fmt.distance(t.distanceMeters)) · \(Fmt.minutes(t.duration)) · 급가속 \(t.count(.hardAccel))회 · 급감속 \(t.count(.hardBrake))회")
                .font(.agSub)
            if t.nightDistanceMeters > 0 {
                Text("야간 주행 \(Fmt.distance(t.nightDistanceMeters))").font(.agSub).foregroundStyle(AG.textSub)
            }
            ForEach(Array(t.events.prefix(5).enumerated()), id: \.offset) { _, e in
                Label("\(e.time.agTime) \(e.kind.label) (\(String(format: "%.1f", abs(e.value)))m/s²)",
                      systemImage: e.kind == .hardBrake ? "arrow.down.circle" : "arrow.up.circle")
                    .font(.agSub).foregroundStyle(AG.caution)
            }
            if t.gapCount > 0 {
                Text("기록이 \(t.gapCount)번 끊겼어요 (화면이 꺼졌거나 신호가 약했어요)").font(.caption).foregroundStyle(AG.textSub)
            }
            if t.duration > RestReminder.continuousLimitSeconds {
                Text("2시간 넘게 이어서 운전했어요. 다음엔 중간에 쉬어 가요.").font(.agSub).foregroundStyle(AG.caution)
            }
        }
        .accessibilityElement(children: .combine)
        .contextMenu {
            Button("이 기록 지우기", role: .destructive) { model.deleteMeasuredTrip(t.id) }
        }
    }

    private func tag(_ t: MeasuredTrip) -> String {
        if t.origin == .fixture { return "시험용 샘플 · 실제 운전 아님" }
        switch t.driverConfirmed {
        case true?: return "직접 운전"
        case false?: return "동승 · 기록에서 제외"
        case nil: return "확인 전"
        }
    }
}
