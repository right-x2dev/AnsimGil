import AnsimGilCore
import SwiftUI

/// 가족 음성 관리(노션 2번 3-1항: 부모님이 사용할 목소리를 직접 선택). 여러 가족의 목소리를 따로 녹음한다.
struct VoiceView: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var audio: AudioService
    @EnvironmentObject var trip: TripController
    @StateObject private var recorder = VoiceRecorder()
    @State private var selectedId: String?
    @State private var addingNew = false
    @State private var recordingPhrase: PhraseID?
    @State private var message: String?
    @State private var confirmDelete = false
    @Environment(\.openURL) private var openURL

    private var selected: VoiceProfile? { model.voiceProfile(selectedId) }

    var body: some View {
        Screen(title: "음성 관리") {
            if TripStateMachine.isActive(trip.snap.state) {
                CautionCard { Text("정차 후 이용해 주세요").font(.agTitle) }
            } else if model.data.voiceProfiles.isEmpty || addingNew {
                ConsentForm(isFirst: model.data.voiceProfiles.isEmpty) { name in
                    if let id = model.addVoiceProfile(speaker: name) {
                        selectedId = id
                        addingNew = false
                        message = "\(name) 님의 목소리를 추가했어요. 문장을 녹음해 주세요."
                    }
                } onCancel: { addingNew = false }
            } else if let p = selected {
                profilePicker(current: p)
                Card {
                    Text("\(p.speakerName) 님이 \(p.agreedAt.agDate)에 사용에 동의했어요").font(.agBody)
                    Text("녹음은 이 휴대폰 안에만 저장되고, 가족 리포트에 붙지 않아요.").font(.agSub).foregroundStyle(AG.textSub)
                }
                if recorder.permission == .denied {
                    CautionCard {
                        Text("마이크 사용이 꺼져 있어요").font(.agBody.weight(.bold))
                        Text("녹음 없이도 기본 음성으로 모든 안내를 들을 수 있어요.").font(.agSub)
                        SecondaryButton("설정에서 마이크 허용하기") {
                            if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                        }
                    }
                }
                SectionTitle("문장별 녹음 (최대 15초)")
                if let message { Text(message).font(.agSub).foregroundStyle(AG.primary) }
                ForEach(PhraseID.recordablePhrases, id: \.self) { phrase in phraseCard(phrase, profile: p) }
                SecondaryButton("\(p.speakerName) 님 목소리 사용 중지·모두 지우기", systemImage: "trash", role: .destructive) { confirmDelete = true }
            }
        }
        .onDisappear { if recorder.isRecording { recorder.stop(save: false) } }
        .confirmationDialog("\(selected?.speakerName ?? "") 님의 목소리를 모두 지울까요?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("모두 지우기", role: .destructive) {
                audio.stopAll()
                if let id = selected?.id { model.deleteVoiceProfile(id) }
                selectedId = nil
                message = nil
            }
            Button("취소", role: .cancel) {}
        } message: {
            Text("녹음 파일과 동의 기록이 지워지고, 이 목소리를 쓰던 안내는 다른 가족 또는 기본 음성으로 돌아가요.")
        }
    }

    private func profilePicker(current: VoiceProfile) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("누구의 목소리인가요?").font(.agBody.weight(.bold))
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(model.data.voiceProfiles) { p in
                        Button { selectedId = p.id; message = nil } label: {
                            Text("\(p.speakerName) (\(p.clips.count))")
                                .font(.agBody.weight(.semibold))
                                .padding(.horizontal, 16).frame(minHeight: AG.minTouch)
                                .foregroundStyle(p.id == current.id ? AG.onPrimary : AG.primary)
                                .background(p.id == current.id ? AG.primary : AG.surface, in: Capsule())
                                .overlay(Capsule().stroke(AG.cardBorder, lineWidth: 1.5))
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(p.id == current.id ? .isSelected : [])
                        .accessibilityLabel("\(p.speakerName), 녹음 \(p.clips.count)개")
                    }
                    Button { addingNew = true; message = nil } label: {
                        Label("목소리 추가", systemImage: "plus")
                            .font(.agBody.weight(.semibold))
                            .padding(.horizontal, 16).frame(minHeight: AG.minTouch)
                            .foregroundStyle(AG.primary)
                            .overlay(Capsule().stroke(AG.primary, style: StrokeStyle(lineWidth: 1.5, dash: [5, 4])))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private func phraseCard(_ phrase: PhraseID, profile p: VoiceProfile) -> some View {
        let info = p.clips[phrase.rawValue]
        let isRec = recorder.isRecording && recordingPhrase == phrase
        return Card {
            Text("“\(phrase.text)”").font(.agBody.weight(.semibold))
            Text(info.map { "녹음됨 · \(Fmt.num($0.duration))초" } ?? "녹음 없음 (기본 음성으로 나와요)")
                .font(.agSub).foregroundStyle(AG.textSub)
            if isRec {
                Text("녹음 중 \(Int(recorder.elapsed))초 / 15초").font(.agBody.weight(.bold)).foregroundStyle(AG.caution)
                BigButton("녹음 끝내기", systemImage: "stop.fill") { recorder.stop(save: true) }
            } else {
                HStack(spacing: 8) {
                    SecondaryButton(info == nil ? "녹음" : "다시 녹음", systemImage: "mic.fill", enabled: !recorder.isRecording) {
                        Task { await record(phrase, profileId: p.id) }
                    }
                    SecondaryButton("기본 듣기", systemImage: "speaker.wave.2", enabled: !recorder.isRecording) { audio.preview(phrase, choice: .standard) }
                }
                if info != nil {
                    HStack(spacing: 8) {
                        SecondaryButton("\(p.speakerName) 듣기", systemImage: "play.fill", enabled: !recorder.isRecording) {
                            audio.preview(phrase, choice: .family, familyVoiceId: p.id)
                        }
                        SecondaryButton("삭제", systemImage: "trash", enabled: !recorder.isRecording, role: .destructive) {
                            audio.stopAll()
                            model.deleteClip(profileId: p.id, phrase: phrase)
                            message = "녹음을 지웠어요. 이 문장은 기본 음성으로 나와요."
                        }
                    }
                }
            }
        }
    }

    private func record(_ phrase: PhraseID, profileId: String) async {
        audio.stopAll()
        if recorder.permission != .granted {
            guard await recorder.requestPermission() else {
                message = "마이크를 허용하지 않아 기본 음성을 사용해요."
                return
            }
        }
        recordingPhrase = phrase
        recorder.start(to: model.newRecordingURL(profileId: profileId, phrase: phrase), onFinish: { url, duration in
            if model.attachClip(profileId: profileId, phrase: phrase, url: url, duration: duration) {
                message = "녹음을 저장했어요. 구간 설정이나 회전 안내 설정에서 이 목소리를 고를 수 있어요."
            } else {
                try? FileManager.default.removeItem(at: url)
            }
            recordingPhrase = nil
        }, onFail: { reason in
            message = reason
            recordingPhrase = nil
        })
    }
}

private struct ConsentForm: View {
    let isFirst: Bool
    let onAgree: (String) -> Void
    let onCancel: () -> Void
    @State private var speaker = ""
    @State private var agree = false

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(isFirst ? "익숙한 가족 목소리로 안내를 들을 수 있어요" : "새 가족 목소리 추가").font(.agTitle)
            Card {
                Text("녹음하는 분이 직접 읽어 주세요").font(.agBody.weight(.bold))
                Text("· 녹음한 목소리는 주의 구간과 회전 직전 안내에만 쓰여요.\n· 이 휴대폰 안에만 저장되고 밖으로 보내지 않아요.\n· 언제든 사용을 멈추고 지울 수 있어요.\n· 앱이 목소리를 흉내 내어 새 문장을 만들지 않아요.")
                    .font(.agSub).foregroundStyle(AG.text)
            }
            TextField("녹음하는 분 이름 (예: 큰딸, 작은아들)", text: $speaker).font(.agBody).padding(12)
                .background(AG.surface, in: RoundedRectangle(cornerRadius: 12))
            LabeledToggle(title: "위 내용을 읽고 동의해요", isOn: $agree)
            BigButton("동의하고 시작", enabled: agree && !speaker.trimmingCharacters(in: .whitespaces).isEmpty) {
                onAgree(String(speaker.trimmingCharacters(in: .whitespaces).prefix(12)))
            }
            if !isFirst { SecondaryButton("취소", action: onCancel) }
            Text("시연에서 대신 녹음한 경우에는 '시연용 녹음'이라고 밝혀 주세요.").font(.agSub).foregroundStyle(AG.textSub)
        }
    }
}

/// 가족 음성을 고를 때 어느 가족인지 고르는 칸. 가족 목소리가 없으면 안내 문구를 보여준다.
struct FamilyVoicePicker: View {
    @EnvironmentObject var model: AppModel
    let phrase: PhraseID?
    @Binding var selection: String?

    var body: some View {
        let profiles = model.data.voiceProfiles
        if profiles.isEmpty {
            Text("아직 녹음한 가족 목소리가 없어서 기본 음성으로 나와요. 더보기 → 음성 관리에서 녹음할 수 있어요.")
                .font(.agSub).foregroundStyle(AG.caution)
        } else {
            Picker("누구의 목소리", selection: Binding(get: { selection ?? profiles[0].id }, set: { selection = $0 })) {
                ForEach(profiles) { Text($0.speakerName).tag($0.id) }
            }
            .pickerStyle(.segmented)
            if let phrase, model.voiceClip(for: phrase, profileId: selection) == nil {
                Text("\(model.voiceProfile(selection)?.speakerName ?? "") 님이 이 문장을 아직 녹음하지 않아 기본 음성으로 나와요.")
                    .font(.agSub).foregroundStyle(AG.caution)
            }
        }
    }
}

/// 안심 노력 혜택. 위: 내 앱 기록으로 매긴 점수(측정 가능한 항목만), 아래: 사업안의 예시 배점.
struct BenefitsView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        let items = BenefitCalculator.items(trips: model.data.trips, checks: model.data.conditionChecks, measured: model.data.measuredTrips, now: Date())
        let total = BenefitCalculator.measuredTotal(items)
        let points = BenefitCalculator.monthlyPoints(items)
        let example = BenefitExample.demo
        Screen(title: "안심 노력 혜택") {
            Text("잘 달리는 사람이 아니라, 안전을 선택하는 사람에게 보상하는 구상이에요.").font(.agBody)

            SectionTitle("내 기록으로 본 점수 (최근 30일)")
            OriginTag(text: "앱 기록 기준 · 보험 할인 확정 아님")
            Card {
                ForEach(items, id: \.name) { i in
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(alignment: .firstTextBaseline) {
                            Text(i.name).font(.agBody.weight(.semibold))
                            Spacer()
                            Text(i.points.map { "\($0) / \(i.maxPoints)" } ?? "측정 전").font(.agBody.weight(.bold))
                                .foregroundStyle(i.points == nil ? AG.textSub : AG.text)
                        }
                        switch i.status {
                        case let .measured(_, basis): Text(basis).font(.agSub).foregroundStyle(AG.textSub)
                        case let .notMeasured(reason): Text(reason).font(.agSub).foregroundStyle(AG.textSub)
                        }
                    }
                    .accessibilityElement(children: .combine)
                    if i.name != items.last?.name { Divider() }
                }
            }
            if let total, let points {
                Card(background: AG.primaryContainer, border: AG.primary, borderWidth: 2) {
                    Text("측정한 항목 \(total.points) / \(total.max)점").font(.agTitle)
                    Label("이번 달 안심 포인트 \(points.formatted())P", systemImage: "star.circle.fill").font(.agHeadline)
                    Text("측정한 항목 점수 × 10으로 환산한 예시 포인트예요. 현금 가치가 없고, 보험·이동 서비스 제휴가 생기면 혜택으로 바꾸는 구상이에요.")
                        .font(.agSub).foregroundStyle(AG.textSub)
                    Text("측정 전 항목이 있어서 100점 만점 총점은 아직 만들지 않아요.").font(.agSub).foregroundStyle(AG.textSub)
                }
            } else {
                Card {
                    Text("아직 점수를 매길 기록이 없어요").font(.agBody)
                    Text("주의 구간을 등록하고 다녀오거나, 출발 전 컨디션 체크에 답하면 점수가 생겨요.").font(.agSub).foregroundStyle(AG.textSub)
                }
            }

            SectionTitle("사업안 예시 배점")
            OriginTag(text: "예시 점수 · 보험 할인 확정 아님")
            Card {
                ForEach(example.items, id: \.name) { i in StatRow(label: i.name, value: "\(i.examplePoints) / \(i.maxPoints)") }
                Divider()
                StatRow(label: "예시 합계", value: "\(example.exampleTotal) / \(example.maxTotal)")
                Text("사업안의 예시 기준 \(BenefitExample.exampleThreshold)점 이상이면 혜택 구간에 들어가는 구상이에요.").font(.agSub).foregroundStyle(AG.textSub)
            }

            SectionTitle("제휴 구상")
            ForEach(PartnerIdeas.all, id: \.title) { p in
                Card {
                    Text(p.title).font(.agBody.weight(.bold))
                    Text(p.detail).font(.agSub).foregroundStyle(AG.textSub)
                    if p.title == "건강 체크 연계" {
                        let done = HealthCheckKind.allCases.compactMap { k in model.healthCheckDate(k).map { "\(k.title) \($0.agDate)" } }
                        Text(done.isEmpty ? "참여 기록 없음 · 더보기 → 교통안전교육·인지 검사에서 적을 수 있어요" : "내 참여 기록: " + done.joined(separator: ", "))
                            .font(.agSub).foregroundStyle(done.isEmpty ? AG.textSub : AG.primary)
                    }
                }
            }
            Text("보험 상품 종류와 할인 조건은 실제 제휴 때 정해요. 신청·적립은 일어나지 않아요.").font(.agSub).foregroundStyle(AG.textSub)
        }
    }
}

/// 교통안전교육·인지 검사 안내와 참여 기록(노션 1번 교육 안내, 2번 건강 체크 연계).
struct EducationView: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.openURL) private var openURL
    private let educationURL = URL(string: "https://www.safedriving.or.kr/oldTraSafeEdu/selectOldTraSafeEduGuide.do")!

    var body: some View {
        Screen(title: "교통안전교육·인지 검사") {
            Card {
                Label("고령 운전자 교통안전교육", systemImage: "graduationcap.fill").font(.agTitle)
                Text("한국도로교통공단은 65세 이상 운전자에게 교통안전교육을 권장하고, 75세 이상 운전자에게는 의무교육을 운영해요.")
                    .font(.agBody)
                SecondaryButton("교육 안내 페이지 열기", systemImage: "safari") { openURL(educationURL) }
                Text("한국도로교통공단 안전운전 통합민원 사이트로 이동해요.").font(.agSub).foregroundStyle(AG.textSub)
            }
            Card {
                Label("치매안심센터 인지 검사", systemImage: "brain.head.profile").font(.agTitle)
                Text("가까운 보건소나 치매안심센터에서 인지 선별검사를 받을 수 있어요. 운전을 계속해도 되는지 판정하는 곳이 아니라, 내 상태를 미리 살펴보는 검사예요.")
                    .font(.agBody)
            }

            SectionTitle("내 참여 기록")
            Text("직접 적는 기록이에요. 확인 서류가 아니에요.").font(.agSub).foregroundStyle(AG.textSub)
            ForEach(HealthCheckKind.allCases, id: \.self) { kind in
                HealthCheckRow(kind: kind)
            }
            Text("안심 노력 혜택의 '건강 체크 연계' 구상에 함께 표시돼요.").font(.agSub).foregroundStyle(AG.textSub)
        }
    }
}

private struct HealthCheckRow: View {
    @EnvironmentObject var model: AppModel
    let kind: HealthCheckKind
    @State private var date = Date()

    var body: some View {
        let saved = model.healthCheckDate(kind)
        Card {
            Text(kind.title).font(.agBody.weight(.bold))
            if let saved {
                Label("\(saved.agDate)에 참여했어요", systemImage: "checkmark.seal.fill").font(.agBody).foregroundStyle(AG.primary)
                SecondaryButton("기록 지우기", role: .destructive) { model.setHealthCheck(kind, date: nil) }
            } else {
                DatePicker("참여한 날", selection: $date, in: ...Date(), displayedComponents: .date)
                    .font(.agBody)
                    .environment(\.locale, Locale(identifier: "ko_KR"))
                BigButton("참여했어요") { model.setHealthCheck(kind, date: date) }
            }
        }
    }
}
