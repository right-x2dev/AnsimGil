import AnsimGilCore
import SwiftUI

struct HomeView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        Screen(title: "안심길") {
            Text("어디로 갈까요?").font(.agHuge).foregroundStyle(AG.text).padding(.top, 4)
            BigButton("목적지 고르기", systemImage: "magnifyingglass") { model.homePath.append(.destination) }

            HStack(spacing: 10) {
                ForEach(DemoScenario.places) { p in
                    Button {
                        model.chooseDestination(p)
                        model.homePath.append(.compare)
                    } label: {
                        VStack(spacing: 6) {
                            Image(systemName: icon(p.kind)).font(.title)
                            Text(p.kind.label).font(.agBody.weight(.semibold))
                        }
                        .frame(maxWidth: .infinity, minHeight: 88)
                        .foregroundStyle(AG.primary)
                        .background(AG.surface, in: RoundedRectangle(cornerRadius: AG.radius, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: AG.radius, style: .continuous).stroke(AG.cardBorder, lineWidth: 2))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("\(p.name)으로 가기")
                }
            }

            Card(background: AG.primaryContainer, border: AG.primaryContainer) {
                Label("출발 전 안내", systemImage: "sun.horizon.fill").font(.agTitle).foregroundStyle(AG.text)
                if let sunset = SunCalculator.sunset(on: Date()) {
                    Text("오늘 해 지는 시각 \(sunset.agTime)").font(.agBody).foregroundStyle(AG.text)
                }
                Text("출발 시간과 컨디션을 30초만 확인해 보세요.").font(.agSub).foregroundStyle(AG.textSub)
                SecondaryButton("출발 시간·컨디션 확인", systemImage: "clock") { model.homePath.append(.departure) }
            }

            HStack {
                SectionTitle("내가 등록한 주의 구간")
                Spacer()
                Button("모두 보기") { model.homePath.append(.zones) }.font(.agBody).frame(minHeight: AG.minTouch)
            }
            if model.data.zones.isEmpty {
                Card {
                    Text("아직 등록한 구간이 없어요").font(.agBody).foregroundStyle(AG.text)
                    Text("부담되는 교차로나 차선 변경이 어려운 곳을 등록해 보세요.").font(.agSub).foregroundStyle(AG.textSub)
                    SecondaryButton("주의 구간 등록", systemImage: "plus") { model.homePath.append(.zoneEdit(nil)) }
                }
            } else {
                ForEach(model.data.zones) { z in
                    Button { model.homePath.append(.zoneEdit(z.id)) } label: { ZoneRow(zone: z) }.buttonStyle(.plain)
                }
            }
        }
    }

    private func icon(_ k: PlaceKind) -> String {
        switch k {
        case .hospital: "cross.case.fill"
        case .market: "basket.fill"
        case .home: "house.fill"
        case .custom: "star.fill"
        }
    }
}

struct ZoneRow: View {
    @EnvironmentObject var model: AppModel
    let zone: CautionZone

    private var voiceLabel: String {
        guard zone.voiceChoice == .family, let p = model.voiceProfile(zone.familyVoiceId) else { return VoiceChoice.standard.label }
        return "\(p.speakerName) 목소리"
    }

    var body: some View {
        CautionCard {
            HStack(alignment: .top) {
                Image(systemName: "exclamationmark.triangle.fill").foregroundStyle(AG.caution).font(.title2)
                VStack(alignment: .leading, spacing: 4) {
                    Text(zone.name).font(.agBody.weight(.bold)).foregroundStyle(AG.text)
                    Text(zone.reasonText).font(.agSub).foregroundStyle(AG.textSub)
                    Text([zone.avoidEnabled ? "피해 가기 켜짐" : "피해 가기 꺼짐",
                          zone.guidanceEnabled ? "미리 알림 켜짐" : "미리 알림 꺼짐",
                          voiceLabel].joined(separator: " · "))
                        .font(.agSub).foregroundStyle(AG.textSub)
                }
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(AG.textSub)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityHint("눌러서 고치기")
    }
}

struct DestinationView: View {
    @EnvironmentObject var model: AppModel
    @State private var newName = ""
    @State private var target = DemoScenario.hospital.id

    var body: some View {
        Screen(title: "목적지") {
            SectionTitle("자주 가는 곳")
            ForEach(DemoScenario.places) { p in
                SecondaryButton(p.name + (DemoScenario.candidates(to: p.id).isEmpty ? " (준비 중)" : "")) {
                    model.chooseDestination(p)
                    model.homePath.append(.compare)
                }
            }
            if !model.data.favorites.isEmpty {
                SectionTitle("이름 붙인 장소")
                ForEach(model.data.favorites) { f in
                    if let p = DemoScenario.place(f.targetPlaceId) {
                        HStack {
                            SecondaryButton("\(f.name) (\(p.name))", systemImage: "star.fill") {
                                model.chooseDestination(p, label: f.name)
                                model.homePath.append(.compare)
                            }
                            Button(role: .destructive) { model.deleteFavorite(f.id) } label: {
                                Image(systemName: "trash").frame(width: AG.minTouch, height: AG.minTouch)
                            }
                            .accessibilityLabel("\(f.name) 지우기")
                        }
                    }
                }
            }
            SectionTitle("이름 붙여 저장")
            Card {
                TextField("예: 단골 병원", text: $newName)
                    .font(.agBody)
                    .padding(12)
                    .background(AG.background, in: RoundedRectangle(cornerRadius: 12))
                Picker("가리키는 곳", selection: $target) {
                    ForEach(DemoScenario.places) { Text($0.name).tag($0.id) }
                }
                .pickerStyle(.segmented)
                BigButton("저장", enabled: !newName.trimmingCharacters(in: .whitespaces).isEmpty) {
                    if let p = DemoScenario.place(target) { model.addFavorite(name: newName, target: p); newName = "" }
                }
            }
                    }
    }
}

struct ZoneListView: View {
    @EnvironmentObject var model: AppModel
    let onEdit: (String?) -> Void

    var body: some View {
        Screen(title: "주의 구간") {
            BigButton("새 구간 등록", systemImage: "plus") { onEdit(nil) }
            if model.data.zones.isEmpty {
                Text("등록한 구간이 없어요").font(.agBody).foregroundStyle(AG.textSub)
            }
            ForEach(model.data.zones) { z in
                Button { onEdit(z.id) } label: { ZoneRow(zone: z) }.buttonStyle(.plain)
            }
            RoadDiagram(zones: model.data.zones, accessibilityText: "등록한 구간 \(model.data.zones.count)곳이 표시된 도로 그림")
        }
    }
}

struct ZoneEditView: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    let zoneId: String?

    @State private var name = ""
    @State private var point: DiagramPoint?
    @State private var radius = ZoneRules.defaultRadius
    @State private var reason: ZoneReason = .narrowView
    @State private var customReason = ""
    @State private var memo = ""
    @State private var avoid = true
    @State private var guide = true
    @State private var voice: VoiceChoice = .standard
    @State private var familyVoiceId: String?
    @State private var errors: [ZoneField: String] = [:]
    @State private var loaded = false
    @State private var confirmDelete = false

    var body: some View {
        Screen(title: zoneId == nil ? "구간 등록" : "구간 고치기") {
            field("이름", error: errors[.name]) {
                TextField("예: 병원 앞 교차로", text: $name).font(.agBody).padding(12)
                    .background(AG.surface, in: RoundedRectangle(cornerRadius: 12))
            }
            field("위치", error: errors[.location]) {
                RoadDiagram(zones: model.data.zones.filter { $0.id != zoneId }, draftPoint: point,
                            accessibilityText: point == nil ? "도로 그림. 위치를 아직 고르지 않았어요" : "도로 그림. 고른 위치가 표시되어 있어요",
                            onTap: { p in
                                if let s = Geometry.snapToRoads(DemoScenario.roadPolylines, p), s.distance < 600 { point = s.point }
                            })
                Text("그림에서 도로를 누르면 가장 가까운 도로 위 지점이 골라져요.").font(.agSub).foregroundStyle(AG.textSub)
                SecondaryButton("\(DemoScenario.j01Name) 바로 고르기", systemImage: "mappin") {
                    point = DemoScenario.j01Point
                    if name.trimmingCharacters(in: .whitespaces).isEmpty { name = DemoScenario.j01Name }
                }
            }
            field("반경 \(Int(radius))m", error: nil) {
                Slider(value: $radius, in: ZoneRules.minRadius...ZoneRules.maxRadius, step: 50)
                    .accessibilityValue("\(Int(radius))미터")
            }
            field("부담되는 이유", error: errors[.customReason]) {
                ForEach(ZoneReason.allCases, id: \.self) { r in
                    Button { reason = r } label: {
                        HStack {
                            Image(systemName: reason == r ? "largecircle.fill.circle" : "circle")
                            Text(r.label).font(.agBody)
                            Spacer()
                        }
                        .foregroundStyle(AG.text)
                        .frame(minHeight: AG.minTouch)
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(reason == r ? .isSelected : [])
                }
                if reason == .custom {
                    TextField("이유를 적어 주세요", text: $customReason).font(.agBody).padding(12)
                        .background(AG.surface, in: RoundedRectangle(cornerRadius: 12))
                }
            }
            Card {
                LabeledToggle(title: "이 구간 피해 가기", detail: "경로 비교에서 피하는 길을 찾아요", isOn: $avoid)
                LabeledToggle(title: "가까워지면 미리 알려주기", detail: "1km·500m·200m 전에 안내해요", isOn: $guide)
                Text("바로 앞(200m) 안내 음성").font(.agSub).foregroundStyle(AG.textSub)
                Picker("바로 앞 안내 음성", selection: $voice) {
                    ForEach(VoiceChoice.allCases, id: \.self) { Text($0.label).tag($0) }
                }
                .pickerStyle(.segmented)
                if voice == .family {
                    FamilyVoicePicker(phrase: GuidancePhrases.closePhrase(reason), selection: $familyVoiceId)
                }
            }
            field("메모 (\(memo.count)/\(ZoneRules.memoMax))", error: errors[.memo]) {
                TextField("선택 사항", text: $memo, axis: .vertical).font(.agBody).lineLimit(2...4).padding(12)
                    .background(AG.surface, in: RoundedRectangle(cornerRadius: 12))
            }
            BigButton("저장", systemImage: "checkmark") { save() }
            SecondaryButton("취소") { dismiss() }
            if zoneId != nil {
                SecondaryButton("이 구간 지우기", systemImage: "trash", role: .destructive) { confirmDelete = true }
            }
        }
        .onAppear(perform: load)
        .confirmationDialog("이 구간을 지울까요?", isPresented: $confirmDelete, titleVisibility: .visible) {
            Button("지우기", role: .destructive) {
                if let id = zoneId { model.deleteZone(id) }
                dismiss()
            }
            Button("취소", role: .cancel) {}
        } message: {
            Text("경로와 안내 대상에서 바로 빠져요.")
        }
    }

    @ViewBuilder
    private func field<C: View>(_ title: String, error: String?, @ViewBuilder content: () -> C) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).font(.agBody.weight(.bold)).foregroundStyle(AG.text)
            content()
            if let error {
                Label(error, systemImage: "exclamationmark.circle.fill").font(.agSub).foregroundStyle(AG.error)
            }
        }
    }

    private func load() {
        guard !loaded else { return }
        loaded = true
        if zoneId == nil, model.demoPrefillZone {
            name = DemoScenario.j01Name
            point = DemoScenario.j01Point
            if let p = model.data.voiceProfiles.first { voice = .family; familyVoiceId = p.id }
            return
        }
        guard let id = zoneId, let z = model.zone(id) else { return }
        name = z.name; point = z.point; radius = z.radiusMeters; reason = z.reason
        customReason = z.customReason ?? ""; memo = z.memo; avoid = z.avoidEnabled; guide = z.guidanceEnabled; voice = z.voiceChoice
        familyVoiceId = z.familyVoiceId
    }

    private func save() {
        errors = validateZoneDraft(name: name, point: point, reason: reason, customReason: customReason, memo: memo)
        guard errors.isEmpty, let point else { return }
        let existing = zoneId.flatMap { model.zone($0) }
        let zone = CautionZone(
            id: existing?.id ?? UUID().uuidString, name: name.trimmingCharacters(in: .whitespacesAndNewlines), point: point,
            radiusMeters: radius, reason: reason, customReason: reason == .custom ? customReason.trimmingCharacters(in: .whitespaces) : nil,
            memo: memo, avoidEnabled: avoid, guidanceEnabled: guide, voiceChoice: voice,
            familyVoiceId: voice == .family ? (familyVoiceId ?? model.data.voiceProfiles.first?.id) : nil, origin: .selfReported,
            createdAt: existing?.createdAt ?? Date()
        )
        if model.saveZone(zone) { dismiss() }
    }
}
