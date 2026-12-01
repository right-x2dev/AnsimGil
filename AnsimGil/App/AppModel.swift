import AnsimGilCore
import Foundation
import SwiftUI

struct AppSettings: Codable, Hashable {
    /// 모의주행 재생 배속: 1·10·30.
    var speed: Int = 10
    var guidance = GuidanceOptions()
    /// 회전 직전 안내에 쓸 가족 목소리(없으면 첫 번째 가족 목소리).
    var turnFamilyVoiceId: String?
}

/// 이전 버전의 가족 음성 동의(한 명). 읽을 때 VoiceProfile로 옮긴다.
struct VoiceConsent: Codable, Hashable {
    var speakerName: String
    var agreedAt: Date
    var version: Int = 1
}

struct VoiceClipInfo: Codable, Hashable {
    var phrase: PhraseID
    /// 앱 내부 voices 폴더 안의 파일 이름(전체 경로를 저장하지 않는다).
    var fileName: String
    var duration: Double
    var recordedAt: Date
}

/// 가족 한 사람의 목소리. 사용 동의는 시제품 기록이며 본인 확인이나 법적 인증 기능이 아니다.
struct VoiceProfile: Codable, Hashable, Identifiable {
    var id: String = UUID().uuidString
    var speakerName: String
    var agreedAt: Date
    var consentVersion: Int = 1
    /// 문구(PhraseID.rawValue)별 녹음.
    var clips: [String: VoiceClipInfo] = [:]
}

/// 기기에 저장하는 전체 자료. 예시 자료(fixture)는 저장하지 않고 코드에서 만든다.
/// 새 항목이 늘어도 이전 파일을 읽을 수 있도록 모든 항목을 '있으면 읽기'로 디코딩한다.
struct AppData: Codable {
    var onboarded = false
    var settings = AppSettings()
    var zones: [CautionZone] = []
    var favorites: [FavoritePlace] = []
    var trips: [TripRecord] = []
    var conditionChecks: [ConditionCheck] = []
    var pledges = PledgeSettings()
    var share = ShareSelection()
    var voiceProfiles: [VoiceProfile] = []
    /// 교통안전교육·인지 검사 참여일(직접 입력). 키는 HealthCheckKind.rawValue.
    var healthChecks: [String: Date] = [:]
    /// 실제 운전 기록(위치 기반). 직접 운전 확인 전 기록도 함께 둔다.
    var measuredTrips: [MeasuredTrip] = []
    var measurementEnabled = false

    init() {}

    private enum CodingKeys: String, CodingKey {
        case onboarded, settings, zones, favorites, trips, conditionChecks, pledges, share, voiceProfiles, healthChecks
        case measuredTrips, measurementEnabled
        // 이전 버전
        case voiceConsent, voiceClips
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        onboarded = try c.decodeIfPresent(Bool.self, forKey: .onboarded) ?? false
        settings = try c.decodeIfPresent(AppSettings.self, forKey: .settings) ?? AppSettings()
        zones = try c.decodeIfPresent([CautionZone].self, forKey: .zones) ?? []
        favorites = try c.decodeIfPresent([FavoritePlace].self, forKey: .favorites) ?? []
        trips = try c.decodeIfPresent([TripRecord].self, forKey: .trips) ?? []
        conditionChecks = try c.decodeIfPresent([ConditionCheck].self, forKey: .conditionChecks) ?? []
        pledges = try c.decodeIfPresent(PledgeSettings.self, forKey: .pledges) ?? PledgeSettings()
        share = try c.decodeIfPresent(ShareSelection.self, forKey: .share) ?? ShareSelection()
        voiceProfiles = try c.decodeIfPresent([VoiceProfile].self, forKey: .voiceProfiles) ?? []
        healthChecks = try c.decodeIfPresent([String: Date].self, forKey: .healthChecks) ?? [:]
        measuredTrips = try c.decodeIfPresent([MeasuredTrip].self, forKey: .measuredTrips) ?? []
        measurementEnabled = try c.decodeIfPresent(Bool.self, forKey: .measurementEnabled) ?? false
        if voiceProfiles.isEmpty, let old = try c.decodeIfPresent(VoiceConsent.self, forKey: .voiceConsent) {
            let clips = try c.decodeIfPresent([String: VoiceClipInfo].self, forKey: .voiceClips) ?? [:]
            voiceProfiles = [VoiceProfile(speakerName: old.speakerName, agreedAt: old.agreedAt, consentVersion: old.version, clips: clips)]
        }
    }

    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(onboarded, forKey: .onboarded)
        try c.encode(settings, forKey: .settings)
        try c.encode(zones, forKey: .zones)
        try c.encode(favorites, forKey: .favorites)
        try c.encode(trips, forKey: .trips)
        try c.encode(conditionChecks, forKey: .conditionChecks)
        try c.encode(pledges, forKey: .pledges)
        try c.encode(share, forKey: .share)
        try c.encode(voiceProfiles, forKey: .voiceProfiles)
        try c.encode(healthChecks, forKey: .healthChecks)
        try c.encode(measuredTrips, forKey: .measuredTrips)
        try c.encode(measurementEnabled, forKey: .measurementEnabled)
    }
}

enum HomeRoute: Hashable {
    case destination, zones, zoneEdit(String?), compare, departure
}

enum MoreRoute: Hashable {
    case voice, pledges, subscription, benefits, parking, store, settings, zones, zoneEdit(String?), education
}

enum AppTab: Hashable { case home, history, family, more }

/// 앱 상태와 로컬 저장. 화면은 이 객체를 통해서만 파일·저장을 다룬다.
@MainActor
final class AppModel: ObservableObject {
    @Published private(set) var data: AppData
    @Published var saveError: String?
    @Published var loadWarning: String?

    // 화면 이동
    @Published var tab: AppTab = .home
    @Published var homePath: [HomeRoute] = []
    @Published var morePath: [MoreRoute] = []
    @Published var showDrive = false
    // 자동 시연
    @Published var demoPrefillZone = false
    @Published var demoShare = false

    // 이번 계획
    @Published var destination: Place?
    @Published var destinationLabel: String?
    @Published var chosenPlan: RoutePlan?

    private let fileURL: URL
    let voicesDir: URL

    init(directory: URL? = nil) {
        let base = directory ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("AnsimGil", isDirectory: true)
        try? FileManager.default.createDirectory(at: base, withIntermediateDirectories: true)
        fileURL = base.appendingPathComponent("ansimgil.json")
        voicesDir = base.appendingPathComponent("voices", isDirectory: true)
        try? FileManager.default.createDirectory(at: voicesDir, withIntermediateDirectories: true)
        Self.excludeFromBackup(base)
        Self.excludeFromBackup(voicesDir)

        var loaded = AppData()
        var warning: String?
        if FileManager.default.fileExists(atPath: fileURL.path) {
            do {
                loaded = try JSONDecoder().decode(AppData.self, from: Data(contentsOf: fileURL))
            } catch {
                // 사용자 자료를 조용히 지우지 않는다. 읽지 못한 파일은 따로 보관한다.
                let backup = base.appendingPathComponent("ansimgil-unreadable-\(Int(Date().timeIntervalSince1970)).json")
                try? FileManager.default.moveItem(at: fileURL, to: backup)
                warning = "저장된 자료를 읽지 못해 새로 시작했어요. 이전 파일은 앱 안에 따로 보관했어요."
            }
        }
        // 파일이 없는 녹음은 연결을 지운다(재실행 때 확인).
        let dir = base.appendingPathComponent("voices")
        for i in loaded.voiceProfiles.indices {
            loaded.voiceProfiles[i].clips = loaded.voiceProfiles[i].clips.filter {
                FileManager.default.fileExists(atPath: dir.appendingPathComponent($0.value.fileName).path)
            }
        }
        data = loaded
        loadWarning = warning
    }

    private static func excludeFromBackup(_ url: URL) {
        var u = url
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? u.setResourceValues(values)
    }

    /// 저장이 끝나야 true. 실패하면 화면에 알리고 입력은 그대로 둔다.
    @discardableResult
    private func commit(_ change: (inout AppData) -> Void) -> Bool {
        var next = data
        change(&next)
        do {
            let encoder = JSONEncoder()
            encoder.outputFormatting = [.sortedKeys]
            try encoder.encode(next).write(to: fileURL, options: [.atomic, .completeFileProtection])
            data = next
            return true
        } catch {
            saveError = "저장하지 못했어요. 다시 시도해 주세요."
            return false
        }
    }

    // MARK: 시작·설정

    func finishOnboarding() { commit { $0.onboarded = true } }

    func setSpeed(_ s: Int) { commit { $0.settings.speed = s } }

    func setTurnGuidance(_ on: Bool) { commit { $0.settings.guidance.turnGuidanceEnabled = on } }

    func setTurnVoice(_ v: VoiceChoice) { commit { $0.settings.guidance.turnCloseVoice = v } }

    func setTurnFamilyVoice(_ id: String?) { commit { $0.settings.turnFamilyVoiceId = id } }

    // MARK: 주의 구간

    func zone(_ id: String) -> CautionZone? { data.zones.first { $0.id == id } }

    @discardableResult
    func saveZone(_ zone: CautionZone) -> Bool {
        var z = zone
        z.updatedAt = Date()
        let ok = commit { d in
            if let i = d.zones.firstIndex(where: { $0.id == z.id }) { d.zones[i] = z } else { d.zones.append(z) }
        }
        if ok { refreshPlanAfterZoneChange() }
        return ok
    }

    func deleteZone(_ id: String) {
        if commit({ $0.zones.removeAll { $0.id == id } }) { refreshPlanAfterZoneChange() }
    }

    /// 구간을 바꾸면 고른 경로의 통과·우회 판정을 다시 계산한다.
    private func refreshPlanAfterZoneChange() {
        guard let plan = chosenPlan else { return }
        chosenPlan = RouteComparator.plan(plan.candidate, kind: plan.kind, zones: data.zones)
    }

    // MARK: 목적지·경로

    func chooseDestination(_ place: Place, label: String? = nil) {
        destination = place
        destinationLabel = label
        chosenPlan = nil
    }

    var destinationName: String { destinationLabel ?? destination?.name ?? "" }

    var comparison: RouteComparison? {
        guard let d = destination else { return nil }
        return RouteComparator.compare(DemoScenario.candidates(to: d.id), zones: data.zones)
    }

    func addFavorite(name: String, target: Place) {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        commit { $0.favorites.append(FavoritePlace(name: String(trimmed.prefix(20)), targetPlaceId: target.id)) }
    }

    func deleteFavorite(_ id: String) { commit { $0.favorites.removeAll { $0.id == id } } }

    // MARK: 기록

    /// 같은 주행은 한 번만 저장한다.
    @discardableResult
    func saveTripOnce(_ record: TripRecord) -> Bool {
        if data.trips.contains(where: { $0.id == record.id }) { return true }
        return commit { $0.trips.insert(record, at: 0) }
    }

    func saveCondition(_ c: ConditionCheck) -> Bool { commit { $0.conditionChecks.insert(c, at: 0) } }

    func setPledge(_ type: PledgeType, _ on: Bool) {
        commit { if on { $0.pledges.enabled.insert(type) } else { $0.pledges.enabled.remove(type) } }
    }

    func setPledgeRadius(_ km: Int) { commit { $0.pledges.radiusKm = km } }

    func setShare(_ s: ShareSelection) { commit { $0.share = s } }

    /// 교육 이수·검사 참여일(직접 입력). nil이면 기록을 지운다.
    func setHealthCheck(_ kind: HealthCheckKind, date: Date?) { commit { $0.healthChecks[kind.rawValue] = date } }

    func healthCheckDate(_ kind: HealthCheckKind) -> Date? { data.healthChecks[kind.rawValue] }

    // MARK: 실제 운전 기록

    func setMeasurementEnabled(_ on: Bool) { commit { $0.measurementEnabled = on } }

    @discardableResult
    func saveMeasuredTrip(_ t: MeasuredTrip) -> Bool {
        if data.measuredTrips.contains(where: { $0.id == t.id }) { return true }
        return commit { $0.measuredTrips.insert(t, at: 0) }
    }

    /// 직접 운전했는지 확인. false면 동승·대중교통으로 보고 점수·비교에서 뺀다.
    func confirmDriver(_ id: String, _ drove: Bool) {
        commit { d in if let i = d.measuredTrips.firstIndex(where: { $0.id == id }) { d.measuredTrips[i].driverConfirmed = drove } }
    }

    func deleteMeasuredTrip(_ id: String) { commit { $0.measuredTrips.removeAll { $0.id == id } } }

    var pendingConfirmations: [MeasuredTrip] { data.measuredTrips.filter { $0.origin == .measured && $0.driverConfirmed == nil } }

    // MARK: 가족 음성 (여러 명)

    func voiceProfile(_ id: String?) -> VoiceProfile? {
        guard let id else { return data.voiceProfiles.first }
        return data.voiceProfiles.first { $0.id == id } ?? data.voiceProfiles.first
    }

    /// 재생할 가족 녹음 파일. 고른 사람이 없으면 첫 번째 가족 목소리를 쓴다.
    func voiceClip(for phrase: PhraseID, profileId: String?) -> (url: URL, name: String)? {
        guard let p = voiceProfile(profileId), let info = p.clips[phrase.rawValue] else { return nil }
        let url = voicesDir.appendingPathComponent(info.fileName)
        return FileManager.default.fileExists(atPath: url.path) ? (url, p.speakerName) : nil
    }

    func newRecordingURL(profileId: String, phrase: PhraseID) -> URL {
        voicesDir.appendingPathComponent("\(profileId.prefix(8))-\(phrase.rawValue)-\(UUID().uuidString.prefix(8)).m4a")
    }

    /// 동의를 받은 새 가족 목소리를 만든다.
    @discardableResult
    func addVoiceProfile(speaker: String) -> String? {
        let p = VoiceProfile(speakerName: speaker, agreedAt: Date())
        return commit({ $0.voiceProfiles.append(p) }) ? p.id : nil
    }

    /// 녹음 파일 저장에 성공한 뒤에만 연결한다. 같은 문장의 이전 파일은 지운다.
    @discardableResult
    func attachClip(profileId: String, phrase: PhraseID, url: URL, duration: Double) -> Bool {
        guard let idx = data.voiceProfiles.firstIndex(where: { $0.id == profileId }) else { return false }
        let old = data.voiceProfiles[idx].clips[phrase.rawValue]
        let ok = commit {
            $0.voiceProfiles[idx].clips[phrase.rawValue] = VoiceClipInfo(phrase: phrase, fileName: url.lastPathComponent, duration: duration, recordedAt: Date())
        }
        if ok, let old, old.fileName != url.lastPathComponent {
            try? FileManager.default.removeItem(at: voicesDir.appendingPathComponent(old.fileName))
        }
        return ok
    }

    func deleteClip(profileId: String, phrase: PhraseID) {
        guard let idx = data.voiceProfiles.firstIndex(where: { $0.id == profileId }),
              let info = data.voiceProfiles[idx].clips[phrase.rawValue] else { return }
        if commit({ $0.voiceProfiles[idx].clips[phrase.rawValue] = nil }) {
            try? FileManager.default.removeItem(at: voicesDir.appendingPathComponent(info.fileName))
        }
    }

    /// 한 사람의 동의 철회: 그 사람의 녹음과 동의 기록을 지우고, 그 목소리를 고른 곳은 다른 가족 또는 기본 음성으로 돌린다.
    func deleteVoiceProfile(_ id: String) {
        guard let p = data.voiceProfiles.first(where: { $0.id == id }) else { return }
        let files = p.clips.values.map(\.fileName)
        if commit({ d in
            d.voiceProfiles.removeAll { $0.id == id }
            let noneLeft = d.voiceProfiles.isEmpty
            if d.settings.turnFamilyVoiceId == id { d.settings.turnFamilyVoiceId = nil }
            if noneLeft { d.settings.guidance.turnCloseVoice = .standard }
            for i in d.zones.indices {
                if d.zones[i].familyVoiceId == id { d.zones[i].familyVoiceId = nil }
                if noneLeft { d.zones[i].voiceChoice = .standard }
            }
        }) {
            files.forEach { try? FileManager.default.removeItem(at: voicesDir.appendingPathComponent($0)) }
        }
    }

    // MARK: 초기화

    /// 시연 초기화: 구간·모의주행 기록·이름 붙인 장소·공유 설정을 처음 상태로. 녹음은 보존한다.
    func resetDemo() {
        commit { d in
            d.zones = []
            d.trips = []
            d.favorites = []
            d.share = ShareSelection()
            d.conditionChecks = []
            d.healthChecks = [:]
            d.measuredTrips.removeAll { $0.origin == .fixture }
        }
        destination = nil
        chosenPlan = nil
        homePath = []
    }

    /// 전체 삭제: 녹음 파일까지 지우고 시작 화면으로. 예시 자료를 몰래 다시 넣지 않는다.
    func deleteAll() {
        try? FileManager.default.removeItem(at: voicesDir)
        try? FileManager.default.createDirectory(at: voicesDir, withIntermediateDirectories: true)
        commit { $0 = AppData() }
        destination = nil
        chosenPlan = nil
        homePath = []
        morePath = []
        tab = .home
    }
}
