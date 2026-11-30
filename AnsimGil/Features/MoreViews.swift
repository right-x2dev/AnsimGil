import AnsimGilCore
import SwiftUI

struct MoreView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        Screen(title: "더보기") {
            row("음성 관리", "가족 목소리 녹음·듣기·삭제", "waveform", .voice)
            row("주의 구간", "등록·고치기·지우기", "exclamationmark.triangle", .zones)
            row("운전 약속", "스스로 정하는 운전 약속", "hand.raised", .pledges)
            SectionTitle("서비스 안내")
            row("요금제 안내", "1개월 무료 후 월 5,900원 (구상)", "creditcard", .subscription)
            row("안심 노력 혜택", "내 기록으로 본 점수·월 포인트", "gift", .benefits)
            row("교통안전교육·인지 검사", "교육 안내와 참여 기록", "graduationcap", .education)
            row("쉬운 주차장", "예시 주차장 비교", "parkingsign", .parking)
            row("안전용품", "예시 상품 소개", "bag", .store)
            SectionTitle("앱")
            row("설정", "재생 속도·회전 안내·초기화", "gearshape", .settings)
        }
    }

    private func row(_ title: String, _ detail: String, _ icon: String, _ route: MoreRoute) -> some View {
        Button { model.morePath.append(route) } label: {
            Card {
                HStack(spacing: 14) {
                    Image(systemName: icon).font(.title2).foregroundStyle(AG.primary).frame(width: 36)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title).font(.agBody.weight(.bold)).foregroundStyle(AG.text)
                        Text(detail).font(.agSub).foregroundStyle(AG.textSub)
                    }
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(AG.textSub)
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
    }
}

struct PledgesView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        Screen(title: "운전 약속") {
            Text("스스로 정하는 약속이에요. 법적인 조건부 면허가 아니에요.").font(.agSub).foregroundStyle(AG.textSub)
            ForEach(PledgeType.allCases, id: \.self) { t in
                Card {
                    LabeledToggle(title: t.title, detail: t.detail, isOn: Binding(
                        get: { model.data.pledges.enabled.contains(t) }, set: { model.setPledge(t, $0) }))
                    if t == .nearHome && model.data.pledges.enabled.contains(t) {
                        Stepper("반경 \(model.data.pledges.radiusKm)km", value: Binding(
                            get: { model.data.pledges.radiusKm }, set: { model.setPledgeRadius($0) }), in: 3...30)
                            .font(.agBody)
                    }
                    if model.data.pledges.enabled.contains(t) {
                        Text("이번 달: \(PledgeChecker.status(t, measured: model.data.measuredTrips, now: Date()).label)")
                            .font(.agSub).foregroundStyle(AG.textSub)
                    }
                }
            }
            Text("최근 30일 실제 운전 기록(직접 운전 확인)으로 확인해요. 모의주행으로는 판단하지 않아요. 집 근처 약속은 기준 위치 기능이 아직 없어 확인하지 않아요.").font(.agSub).foregroundStyle(AG.textSub)
        }
    }
}

struct SubscriptionView: View {
    var body: some View {
        Screen(title: "요금제 안내") {
            OriginTag(text: "구독 화면 예시 · 실제 결제 없음")
            Card(background: AG.primaryContainer, border: AG.primary, borderWidth: 2) {
                Text("안심길 구독").font(.agTitle)
                Text("\(SubscriptionPlan.freeMonths)개월 무료, 이후 월 \(Fmt.won(SubscriptionPlan.monthlyPriceWon))").font(.agHeadline)
                ForEach(SubscriptionPlan.features, id: \.self) { Label($0, systemImage: "checkmark").font(.agBody) }
            }
            Text("사업 구상 단계의 가격이에요. 카드 입력·자동 갱신은 만들지 않았어요.").font(.agSub).foregroundStyle(AG.textSub)
        }
    }
}

struct ParkingView: View {
    var body: some View {
        Screen(title: "쉬운 주차장") {
            OriginTag(text: "예시 주차장 · 실제 정보 아님")
            ForEach(ParkingExamples.all, id: \.name) { p in
                Card {
                    Text(p.name).font(.agTitle)
                    StatRow(label: "진입로·통로 폭", value: p.entranceWidth ?? "정보 없음")
                    StatRow(label: "회전 공간", value: p.turningSpace ?? "정보 없음")
                    StatRow(label: "후진 부담", value: p.reversingBurden ?? "정보 없음")
                    StatRow(label: "도보 거리", value: p.walkMinutes.map { "\($0)분" } ?? "정보 없음")
                    StatRow(label: "앞으로 주차", value: yesNo(p.frontParkingAllowed))
                    StatRow(label: "앞으로 나가기", value: yesNo(p.forwardExitPossible))
                }
            }
        }
    }

    private func yesNo(_ v: Bool?) -> String { v.map { $0 ? "가능" : "어려움" } ?? "정보 없음" }
}

struct StoreView: View {
    var body: some View {
        Screen(title: "안전용품") {
            OriginTag(text: "예시 상품 · 주문·결제 없음")
            ForEach(StoreExamples.products, id: \.name) { p in
                Card {
                    Text(p.name).font(.agBody.weight(.bold))
                    Text(p.detail).font(.agSub).foregroundStyle(AG.textSub)
                    Text(p.examplePriceWon.map { "예시 가격 \(Fmt.won($0))" } ?? "가격 미정").font(.agSub)
                }
            }
            SectionTitle("이동 크레딧 (구상)")
            Card {
                Text("운전을 줄이거나 면허를 반납한 뒤에도 이동을 이어갈 수 있도록, 혜택 일부를 택시·이동 서비스 크레딧으로 바꾸는 구상이에요.").font(.agBody)
                Text("실제 전환·사용은 보험사·이동 서비스와 제휴한 뒤에 가능해요.").font(.agSub).foregroundStyle(AG.textSub)
            }
        }
    }
}

struct SettingsView: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var audio: AudioService
    @EnvironmentObject var trip: TripController
    @State private var confirmReset = false
    @State private var confirmDelete = false

    var body: some View {
        Screen(title: "설정") {
            SectionTitle("안내")
            Card {
                LabeledToggle(title: "회전할 때 상황 안내", detail: "차로 미리 옮기기, 주변 차량·건너는 사람 확인을 알려줘요",
                              isOn: Binding(get: { model.data.settings.guidance.turnGuidanceEnabled }, set: { model.setTurnGuidance($0) }))
                Text("회전 직전 안내 음성").font(.agSub).foregroundStyle(AG.textSub)
                Picker("회전 직전 안내 음성", selection: Binding(get: { model.data.settings.guidance.turnCloseVoice }, set: { model.setTurnVoice($0) })) {
                    ForEach(VoiceChoice.allCases, id: \.self) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                if model.data.settings.guidance.turnCloseVoice == .family {
                    FamilyVoicePicker(phrase: .turnCloseRight, selection: Binding(
                        get: { model.data.settings.turnFamilyVoiceId }, set: { model.setTurnFamilyVoice($0) }))
                }
                if !audio.hasKoreanVoice {
                    Text("이 기기에 한국어 음성이 없어 다른 음성으로 읽어요. 설정 → 손쉬운 사용 → 읽기 및 말하기에서 한국어 음성을 받을 수 있어요.")
                        .font(.agSub).foregroundStyle(AG.caution)
                }
            }
            SectionTitle("모의주행 재생 속도")
            Picker("재생 속도", selection: Binding(get: { model.data.settings.speed }, set: { model.setSpeed($0) })) {
                Text("1배").tag(1); Text("10배").tag(10); Text("30배").tag(30)
            }
            .pickerStyle(.segmented)
            Text("10배면 18분 경로가 약 1분 48초 걸려요. 30배는 짧은 시연용이에요.").font(.agSub).foregroundStyle(AG.textSub)

            SectionTitle("권한")
            Card {
                StatRow(label: "마이크", value: "녹음할 때만 물어봐요")
                StatRow(label: "위치", value: "운전 기록을 켤 때만 물어봐요")
            }

            SectionTitle("자료")
            SecondaryButton("시연 초기화", systemImage: "arrow.counterclockwise") { confirmReset = true }
            Text("주의 구간·모의주행 기록·이름 붙인 장소·공유 설정·컨디션 기록을 처음으로 되돌려요. 녹음은 남겨요.").font(.agSub).foregroundStyle(AG.textSub)
            SecondaryButton("모든 자료 삭제", systemImage: "trash", role: .destructive) { confirmDelete = true }
            Text("녹음까지 모두 지우고 시작 화면으로 돌아가요.").font(.agSub).foregroundStyle(AG.textSub)
        }
        .confirmationDialog("시연 초기화할까요?", isPresented: $confirmReset, titleVisibility: .visible) {
            Button("초기화", role: .destructive) { trip.clear(); model.resetDemo() }
            Button("취소", role: .cancel) {}
        }
        .confirmationDialog("모든 자료를 지울까요? 되돌릴 수 없어요.", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("모두 지우기", role: .destructive) { trip.clear(); audio.stopAll(); model.deleteAll() }
            Button("취소", role: .cancel) {}
        }
    }
}
