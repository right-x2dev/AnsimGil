import AVFoundation
import Foundation

/// 가족 음성 녹음. 문구별 최대 15초. 마이크 권한은 녹음 버튼을 누를 때만 요청한다.
@MainActor
final class VoiceRecorder: NSObject, ObservableObject {
    static let maxSeconds: TimeInterval = 15

    enum Permission { case undetermined, granted, denied }

    @Published private(set) var isRecording = false
    @Published private(set) var elapsed: TimeInterval = 0
    @Published private(set) var permission: Permission = .undetermined

    private var recorder: AVAudioRecorder?
    private var timer: Timer?
    private var onFinish: ((URL, TimeInterval) -> Void)?
    private var onFail: ((String) -> Void)?

    override init() {
        super.init()
        refreshPermission()
    }

    func refreshPermission() {
        switch AVAudioApplication.shared.recordPermission {
        case .granted: permission = .granted
        case .denied: permission = .denied
        default: permission = .undetermined
        }
    }

    func requestPermission() async -> Bool {
        let ok = await AVAudioApplication.requestRecordPermission()
        refreshPermission()
        return ok
    }

    func start(to url: URL, onFinish: @escaping (URL, TimeInterval) -> Void, onFail: @escaping (String) -> Void) {
        stop(save: false)
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker])
            try session.setActive(true)
            let settings: [String: Any] = [
                AVFormatIDKey: Int(kAudioFormatMPEG4AAC),
                AVSampleRateKey: 44_100,
                AVNumberOfChannelsKey: 1,
                AVEncoderAudioQualityKey: AVAudioQuality.high.rawValue,
            ]
            let r = try AVAudioRecorder(url: url, settings: settings)
            r.delegate = self
            guard r.record(forDuration: Self.maxSeconds) else {
                onFail("녹음을 시작하지 못했어요")
                return
            }
            recorder = r
            self.onFinish = onFinish
            self.onFail = onFail
            isRecording = true
            elapsed = 0
            timer = Timer.scheduledTimer(withTimeInterval: 0.2, repeats: true) { [weak self] _ in
                Task { @MainActor in self?.elapsed = self?.recorder?.currentTime ?? 0 }
            }
        } catch {
            onFail("녹음을 시작하지 못했어요")
        }
    }

    /// 중지. save가 false면 파일을 지운다(취소).
    func stop(save: Bool = true) {
        guard let r = recorder else { return }
        if !save { onFinish = nil; onFail = nil }
        let duration = r.currentTime
        r.stop()
        if !save { r.deleteRecording() } else { lastDuration = duration }
    }

    private var lastDuration: TimeInterval = 0

    fileprivate func finished(_ r: AVAudioRecorder, ok: Bool) {
        timer?.invalidate()
        timer = nil
        isRecording = false
        let duration = max(lastDuration, elapsed)
        recorder = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        let url = r.url
        if ok, duration >= 0.5, FileManager.default.fileExists(atPath: url.path) {
            onFinish?(url, duration)
        } else {
            try? FileManager.default.removeItem(at: url)
            onFail?("녹음이 너무 짧거나 저장되지 않았어요. 다시 녹음해 주세요.")
        }
        onFinish = nil
        onFail = nil
        lastDuration = 0
    }
}

extension VoiceRecorder: AVAudioRecorderDelegate {
    nonisolated func audioRecorderDidFinishRecording(_ recorder: AVAudioRecorder, successfully flag: Bool) {
        Task { @MainActor in self.finished(recorder, ok: flag) }
    }

    nonisolated func audioRecorderEncodeErrorDidOccur(_ recorder: AVAudioRecorder, error: Error?) {
        Task { @MainActor in self.finished(recorder, ok: false) }
    }
}
