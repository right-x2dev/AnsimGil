import AnsimGilCore
import SwiftUI

/// 예시 날씨 + 계산한 해 시각. 비·눈은 예시 자료이며 화면에 '예시 날씨'로 표시한다.
enum ExampleWeather {
    static func forecast(for day: Date, now: Date = Date()) -> WeatherInfo? {
        guard let rise = SunCalculator.sunrise(on: day), let set = SunCalculator.sunset(on: day) else { return nil }
        return WeatherInfo(sunrise: rise, sunset: set,
                           precipitationHours: [AppTime.date(on: day, hour: 19, minute: 0), AppTime.date(on: day, hour: 20, minute: 0)],
                           observedAt: now, isExample: true, sunIsCalculated: true)
    }
}

struct DepartureView: View {
    @EnvironmentObject var model: AppModel
    @State private var planned = Date()
    @State private var answers: [ConditionQuestion: Int] = [:]
    @State private var savedMessage: String?
    @State private var lastCheck: ConditionCheck?

    private var routeMinutes: Int {
        model.chosenPlan?.minutes ?? model.comparison?.baseline.minutes ?? DemoScenario.r01.scenarioMinutes
    }

    var body: some View {
        let now = Date()
        let result = DepartureAdvisor.advise(planned: planned, routeMinutes: routeMinutes,
                                             weather: ExampleWeather.forecast(for: planned, now: now), now: now)
        Screen(title: "출발 준비") {
            SectionTitle("출발 시간")
            DatePicker("출발 예정", selection: $planned, displayedComponents: [.hourAndMinute])
                .font(.agBody)
                .environment(\.timeZone, AppTime.seoul)
            Text("경로 \(routeMinutes)분 기준 · 도착 예정 \(result.arrival.agTime)").font(.agSub).foregroundStyle(AG.textSub)
            adviceCard(result)
            weatherCard(result)

            SectionTitle("30초 컨디션 체크")
            Text("직접 답한 내용이에요. 진단이 아니에요.").font(.agSub).foregroundStyle(AG.textSub)
            ForEach(ConditionQuestion.allCases, id: \.self) { q in
                Card {
                    Text(q.text).font(.agBody.weight(.bold))
                    ForEach(Array(q.options.enumerated()), id: \.offset) { i, label in
                        Button { answers[q] = i } label: {
                            HStack {
                                Image(systemName: answers[q] == i ? "largecircle.fill.circle" : "circle")
                                Text(label).font(.agBody)
                                Spacer()
                            }
                            .foregroundStyle(AG.text).frame(minHeight: AG.minTouch)
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(answers[q] == i ? .isSelected : [])
                    }
                }
            }
            BigButton("답 저장") { save(skipped: false) }
            SecondaryButton("건너뛰기") { save(skipped: true) }
            if let lastCheck, lastCheck.suggestRest {
                CautionCard {
                    Text("오늘은 조금 쉬었다 가면 어떨까요?").font(.agTitle).foregroundStyle(AG.caution)
                    Text("충분히 쉰 뒤 출발하거나, 오늘 외출을 미루는 것도 방법이에요.").font(.agBody)
                }
            }
            if let savedMessage { Text(savedMessage).font(.agSub).foregroundStyle(AG.primary) }
        }
    }

    @ViewBuilder
    private func adviceCard(_ r: DepartureResult) -> some View {
        switch r.advice {
        case let .fine(target):
            Card(background: AG.primaryContainer, border: AG.primaryContainer) {
                Label("해 지기 전 도착할 수 있어요", systemImage: "sun.max.fill").font(.agTitle)
                Text("\(target.agTime) 전까지 도착하는 일정이에요.").font(.agBody)
            }
        case let .leaveEarlier(rec, minutes):
            CautionCard {
                Label("\(minutes)분 일찍 출발해 보세요", systemImage: "clock.arrow.circlepath").font(.agTitle).foregroundStyle(AG.caution)
                Text("지금 계획이면 해가 진 뒤 도착해요. \(rec.agTime)에 출발하면 해 지기 전에 도착해요.").font(.agBody)
                SecondaryButton("\(rec.agTime) 출발로 바꾸기") { planned = rec }
            }
        case let .leaveLater(rec):
            CautionCard {
                Label("해가 뜬 뒤 출발해 보세요", systemImage: "sunrise.fill").font(.agTitle).foregroundStyle(AG.caution)
                Text("해 뜨는 시각은 \(rec.agTime)이에요.").font(.agBody)
                SecondaryButton("\(rec.agTime) 출발로 바꾸기") { planned = rec }
            }
        case .tooLateToday:
            CautionCard {
                Label("오늘은 해 지기 전 도착이 어려워요", systemImage: "moon.fill").font(.agTitle).foregroundStyle(AG.caution)
                Text("다른 시간대도 살펴보세요. 내일 낮에 다녀오는 것도 방법이에요.").font(.agBody)
            }
        case let .noWeather(reason):
            Card { Label(reason, systemImage: "questionmark.circle").font(.agBody) }
        }
    }

    @ViewBuilder
    private func weatherCard(_ r: DepartureResult) -> some View {
        if let w = ExampleWeather.forecast(for: planned) {
            Card {
                HStack { Text("해·날씨").font(.agTitle); Spacer(); OriginTag(text: "예시 날씨") }
                StatRow(label: "해 뜨는 시각", value: "\(w.sunrise.agTime) (계산값)")
                StatRow(label: "해 지는 시각", value: "\(w.sunset.agTime) (계산값)")
                StatRow(label: "비 예보(예시)", value: w.precipitationHours.map(\.agTime).joined(separator: ", ") + " 시작")
                Text("해 시각은 날짜와 서울 위치로 직접 계산했어요. 비 예보는 예시 자료예요.").font(.agSub).foregroundStyle(AG.textSub)
            }
        }
        if r.suggestHoldOff, let rain = r.precipitationDuringTrip {
            CautionCard {
                Label("가는 동안 비 예보가 있어요", systemImage: "cloud.rain.fill").font(.agTitle).foregroundStyle(AG.caution)
                Text("\(rain.map(\.agTime).joined(separator: ", ")) 무렵 비가 예상돼요(예시). 비가 그친 뒤 출발하거나 오늘은 운전을 미루는 것을 권해요.")
                    .font(.agBody)
            }
        }
    }

    private func save(skipped: Bool) {
        let c = ConditionCheck(date: Date(), answers: skipped ? [:] : answers, skipped: skipped)
        if model.saveCondition(c) {
            lastCheck = c
            savedMessage = skipped ? "건너뛴 것으로 남겼어요" : "내 기록에 '직접 답한 내용'으로 남겼어요"
        }
    }
}

struct HistoryView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        let cmp = ExampleRecords.comparison(reference: Date())
        Screen(title: "내 기록") {
            MeasurementSection()

            SectionTitle("두 기간 비교 (예시)")
            OriginTag(text: "예시 자료 · 실제 측정 아님")
            ComparisonCard(comparison: cmp)

            SectionTitle("모의주행 기록")
            if model.data.trips.isEmpty {
                Text("아직 주행 기록이 없어요").font(.agBody).foregroundStyle(AG.textSub)
            }
            ForEach(model.data.trips) { t in
                Card {
                    HStack {
                        Text(t.destinationName).font(.agBody.weight(.bold))
                        Spacer()
                        Text(t.status == .arrived ? "도착" : "종료한 주행").font(.agSub).foregroundStyle(AG.textSub)
                    }
                    Text("\(t.startedAt.agDate) \(t.startedAt.agTime) · \(t.routeKind.title) · \(Fmt.distance(t.distanceMeters))").font(.agSub)
                    if !t.avoidedZoneNames.isEmpty && t.routeKind == .avoidance {
                        Text("피한 구간: \(t.avoidedZoneNames.joined(separator: ", "))").font(.agSub).foregroundStyle(AG.textSub)
                    }
                    Text("모의주행 · 실제 운전 아님").font(.caption.weight(.semibold)).foregroundStyle(AG.textSub)
                }
                .accessibilityElement(children: .combine)
            }

            SectionTitle("직접 답한 컨디션")
            if model.data.conditionChecks.isEmpty {
                Text("아직 답한 기록이 없어요").font(.agBody).foregroundStyle(AG.textSub)
            }
            ForEach(model.data.conditionChecks.prefix(5)) { c in
                Card {
                    Text("\(c.date.agDate) \(c.date.agTime)").font(.agBody.weight(.semibold))
                    if c.skipped {
                        Text("건너뜀").font(.agSub).foregroundStyle(AG.textSub)
                    } else {
                        ForEach(ConditionQuestion.allCases, id: \.self) { q in
                            if let a = c.answers[q] { Text("\(q.text) \(q.options[a])").font(.agSub) }
                        }
                    }
                }
            }
        }
    }
}

struct ComparisonCard: View {
    let comparison: BaselineComparison

    var body: some View {
        let c = comparison
        Card {
            StatRow(label: c.previous.label, value: "\(c.previous.start.agDate) ~ \(c.previous.end.agDate) · \(Fmt.km(c.previous.distanceKm))")
            StatRow(label: c.recent.label, value: "\(c.recent.start.agDate) ~ \(c.recent.end.agDate) · \(Fmt.km(c.recent.distanceKm))")
            Divider()
            ForEach(c.metrics, id: \.name) { m in
                VStack(alignment: .leading, spacing: 6) {
                    Text(m.name + " (100km당)").font(.agBody.weight(.bold))
                    bar("이전", m.previousPer100 ?? 0, max: maxPer100, color: AG.routeBase)
                    bar("최근", m.recentPer100 ?? 0, max: maxPer100, color: AG.primary)
                    Text(ShareComposer.describe(m.change, prev: m.previousPer100, recent: m.recentPer100)).font(.agSub).foregroundStyle(AG.textSub)
                }
                .accessibilityElement(children: .combine)
            }
            Divider()
            StatRow(label: "야간 주행 비율", value: "\(Fmt.pct((c.previous.nightRatio ?? 0) * 100)) → \(Fmt.pct((c.recent.nightRatio ?? 0) * 100))")
        }
    }

    private var maxPer100: Double {
        comparison.metrics.flatMap { [$0.previousPer100 ?? 0, $0.recentPer100 ?? 0] }.max() ?? 1
    }

    private func bar(_ label: String, _ v: Double, max: Double, color: Color) -> some View {
        HStack(spacing: 8) {
            Text(label).font(.agSub).frame(width: 44, alignment: .leading)
            GeometryReader { g in
                RoundedRectangle(cornerRadius: 6).fill(color).frame(width: max > 0 ? g.size.width * v / max : 0)
            }
            .frame(height: 18)
            Text("\(Fmt.num(v))회").font(.agSub).frame(width: 56, alignment: .trailing)
        }
    }
}

struct FamilyView: View {
    @EnvironmentObject var model: AppModel
    @State private var sel = ShareSelection()
    @State private var loaded = false

    var body: some View {
        // 실제 기록으로 기준선 비교가 되면 그것을, 아니면 예시 자료를 쓴다. 두 출처를 섞지 않는다.
        let real: BaselineComparison? = {
            if case let .compared(c) = MeasuredStats.baseline(model.data.measuredTrips, now: Date()) { return c }
            return nil
        }()
        let cmp = real ?? ExampleRecords.comparison(reference: Date())
        let originLabel = real == nil ? "예시 자료" : "실제 기록"
        let insights = ReportInsights.make(cmp)
        let lastTrip = model.data.trips.first { $0.status == .arrived }
        let plan: PlanShareSource? = lastTrip.map { t in
            let names = t.routeKind == .avoidance ? t.avoidedZoneNames : t.passedZoneNames
            let zones = names.map { n in (name: n, reason: model.data.zones.first { $0.name == n }?.reasonText ?? "등록한 구간") }
            return PlanShareSource(routeKind: t.routeKind, destinationName: t.destinationName, zones: zones)
        }
        let payload = ShareComposer.compose(sel, plan: plan, report: ReportShareSource(originLabel: originLabel, comparison: cmp))

        Screen(title: "가족 공유") {
            Text("위치를 계속 보내지 않아요. 운전자가 고른 내용만 한 번씩 보내요.").font(.agBody).foregroundStyle(AG.text)

            SectionTitle("월간 안심 리포트")
            OriginTag(text: real == nil ? "예시 자료 · 실제 측정 아님 (실제 기록이 기준선 30일을 넘으면 바뀌어요)" : "실제 기록 · 직접 운전한 주행만")
            ComparisonCard(comparison: cmp)

            SectionTitle("살펴볼 점과 제안")
            Text("판정이 아니라, 함께 이야기할 거리예요.").font(.agSub).foregroundStyle(AG.textSub)
            ForEach(insights, id: \.self) { i in
                Card(background: i.tone == .keepGoing ? AG.primaryContainer : AG.warm,
                     border: i.tone == .keepGoing ? AG.primaryContainer : AG.cardBorder) {
                    Label(i.title, systemImage: i.tone == .keepGoing ? "hand.thumbsup.fill" : "bubble.left.and.bubble.right.fill")
                        .font(.agBody.weight(.bold))
                    Text("근거: \(i.basis)").font(.agSub).foregroundStyle(AG.textSub)
                    Text("제안: \(i.suggestion)").font(.agBody)
                }
                .accessibilityElement(children: .combine)
            }

            SectionTitle("보낼 내용 고르기")
            Card {
                Text("처음엔 모두 꺼져 있어요. 운전자만 바꿀 수 있어요.").font(.agSub).foregroundStyle(AG.textSub)
                if lastTrip != nil {
                    LabeledToggle(title: "최근 이동 계획", detail: "어떤 길로 가기로 했는지", isOn: $sel.routeChoice)
                    LabeledToggle(title: "목적지 이름", isOn: $sel.destinationName)
                    LabeledToggle(title: "구간 이름", isOn: $sel.zoneNames)
                } else {
                    Text("도착한 주행이 생기면 이동 계획도 보낼 수 있어요.").font(.agSub).foregroundStyle(AG.textSub)
                }
                LabeledToggle(title: "월간 요약", detail: "주행 거리와 야간 비율", isOn: $sel.monthlySummary)
                LabeledToggle(title: "이전 기간과 비교", isOn: $sel.periodChange)
                LabeledToggle(title: "살펴볼 점과 제안", isOn: $sel.insights)
                ShareBox(payload: payload)
            }

            SectionTitle("가족이 받는 화면 예시")
            Card(background: AG.surfaceAlt, border: AG.surfaceAlt) {
                Text("같은 기기에서 보여주는 예시예요").font(.agSub).foregroundStyle(AG.textSub)
                if let payload {
                    Text(payload.text).font(.agBody)
                } else {
                    Text("아직 받은 내용이 없어요").font(.agBody).foregroundStyle(AG.textSub)
                }
            }
        }
        .onAppear { if !loaded { sel = model.data.share; loaded = true } }
        .onChange(of: sel) { _, v in model.setShare(v) }
    }
}
