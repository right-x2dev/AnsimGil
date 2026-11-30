import AnsimGilCore
import AVFoundation
import Foundation

/// 재생 요청. 같은 key는 한 번만 재생한다.
struct VoiceRequest {
    var key: String
    var phrase: PhraseID
    var choice: VoiceChoice
    var priority: Int
    /// 가족 음성일 때 어느 가족의 목소리인지(없으면 첫 번째).
    var familyVoiceId: String? = nil
    var createdAt = Date()
    /// 재생 직전에 다시 확인한다(주행이 멈췄거나 바뀌었으면 말하지 않는다).
    var stillValid: () -> Bool = { true }
}

struct SpeakingInfo: Equatable {
    var key: String
    var sourceLabel: String
}

/// 한 번에 하나만 말한다. 오래된 안내를 줄 세워 뒤늦게 말하지 않는다.
/// 가족 녹음이 없거나 재생에 실패하면 기본 음성으로 대체한다(글 안내는 화면에 그대로 둔다).
@MainActor
final class AudioService: NSObject, ObservableObject {
    static let priorityGeneral = 1
    static let priorityTurn = 2
    static let priorityCaution = 3
    /// 대기 안내 유효 시간.
    static let pendingTTL: TimeInterval = 6

    @Published private(set) var speaking: SpeakingInfo?
    @Published private(set) var hasKoreanVoice: Bool

    /// 가족 녹음 파일 위치와 녹음한 사람 이름을 알려준다(AppModel이 설정).
    var clipLookup: (PhraseID, String?) -> (url: URL, name: String)? = { _, _ in nil }
    /// 전화·다른 앱 소리 등으로 끊기면 호출(주행 일시정지).
    var onInterrupted: () -> Void = {}

    private let synth = AVSpeechSynthesizer()
    private var player: AVAudioPlayer?
    private var current: VoiceRequest?
    private var pending: VoiceRequest?
    private var playedKeys = Set<String>()
    private let koreanVoice: AVSpeechSynthesisVoice?

    override init() {
        let voice = AVSpeechSynthesisVoice(language: "ko-KR")
        koreanVoice = voice
        hasKoreanVoice = voice != nil
        super.init()
        synth.delegate = self
        NotificationCenter.default.addObserver(self, selector: #selector(handleInterruption(_:)),
                                               name: AVAudioSession.interruptionNotification, object: nil)
        NotificationCenter.default.addObserver(self, selector: #selector(handleRouteChange(_:)),
                                               name: AVAudioSession.routeChangeNotification, object: nil)
    }

    func play(_ req: VoiceRequest) {
        guard !playedKeys.contains(req.key) else { return }
        if let cur = current {
            if req.priority > cur.priority {
                stopCurrent()
                start(req)
            } else if pending == nil || req.priority >= pending!.priority {
                pending = req
            }
            return
        }
        start(req)
    }

    /// 미리듣기(정차 상태에서만 부른다). 같은 문장을 다시 들을 수 있게 key를 매번 새로 만든다.
    func preview(_ phrase: PhraseID, choice: VoiceChoice, familyVoiceId: String? = nil) {
        stopAll()
        play(VoiceRequest(key: "preview-\(UUID().uuidString)", phrase: phrase, choice: choice, priority: Self.priorityCaution, familyVoiceId: familyVoiceId))
    }

    func stopAll() {
        pending = nil
        stopCurrent()
        deactivateSession()
    }

    /// 새 주행을 시작할 때 이전 주행의 재생 이력을 지운다.
    func resetHistory() { playedKeys.removeAll() }

    private func stopCurrent() {
        current = nil
        speaking = nil
        if synth.isSpeaking { synth.stopSpeaking(at: .immediate) }
        player?.stop()
        player = nil
    }

    private func start(_ req: VoiceRequest) {
        guard req.stillValid() else { return finishCurrent() }
        playedKeys.insert(req.key)
        current = req
        activateSession()
        if req.choice == .family, let clip = clipLookup(req.phrase, req.familyVoiceId), playFile(clip.url) {
            speaking = SpeakingInfo(key: req.key, sourceLabel: "가족 음성 (\(clip.name))")
            return
        }
        let label = req.choice == .family ? "기본 음성 (가족 녹음 없음)" : "기본 음성"
        speaking = SpeakingInfo(key: req.key, sourceLabel: label)
        let u = AVSpeechUtterance(string: req.phrase.text)
        u.voice = koreanVoice
        u.rate = AVSpeechUtteranceDefaultSpeechRate * 0.92
        u.volume = 1
        synth.speak(u)
    }

    private func playFile(_ url: URL) -> Bool {
        do {
            let p = try AVAudioPlayer(contentsOf: url)
            p.delegate = self
            p.volume = 1
            guard p.play() else { return false }
            player = p
            return true
        } catch {
            return false
        }
    }

    fileprivate func finishCurrent() {
        current = nil
        speaking = nil
        player = nil
        if let next = pending {
            pending = nil
            if Date().timeIntervalSince(next.createdAt) <= Self.pendingTTL {
                start(next)
                return
            }
        }
        deactivateSession()
    }

    private func activateSession() {
        let s = AVAudioSession.sharedInstance()
        try? s.setCategory(.playback, mode: .voicePrompt, options: [.duckOthers, .interruptSpokenAudioAndMixWithOthers])
        try? s.setActive(true)
    }

    private func deactivateSession() {
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    @objc nonisolated private func handleInterruption(_ note: Notification) {
        guard let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
              AVAudioSession.InterruptionType(rawValue: raw) == .began else { return }
        Task { @MainActor in
            self.stopAll()
            self.onInterrupted()
        }
    }

    @objc nonisolated private func handleRouteChange(_ note: Notification) {
        guard let raw = note.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt,
              AVAudioSession.RouteChangeReason(rawValue: raw) == .oldDeviceUnavailable else { return }
        // 이어폰을 빼면 지금 안내를 멈춘다(스피커로 갑자기 크게 나오지 않게).
        Task { @MainActor in self.stopAll() }
    }
}

extension AudioService: AVSpeechSynthesizerDelegate {
    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        Task { @MainActor in self.finishCurrent() }
    }
}

extension AudioService: AVAudioPlayerDelegate {
    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor in self.finishCurrent() }
    }

    nonisolated func audioPlayerDecodeErrorDidOccur(_ player: AVAudioPlayer, error: Error?) {
        Task { @MainActor in self.finishCurrent() }
    }
}
