import AnsimGilCore
import CoreLocation
import UIKit

/// 실제 운전 기록. 앱 화면이 켜져 있는 동안만 위치를 받는다(백그라운드 기록 없음).
/// 위치는 이 기기 안에서 속도·거리 계산에만 쓰고, 원시 위치는 저장하지 않으며 밖으로 보내지 않는다.
@MainActor
final class MeasurementController: NSObject, ObservableObject {
    enum Permission { case notAsked, allowed, denied, restricted }

    @Published private(set) var live: DrivingRecorder.Live?
    @Published private(set) var permission: Permission = .notAsked
    @Published private(set) var preciseLocation = true
    @Published private(set) var lastSampleAt: Date?
    /// 마지막 위치 신호(속도 m/s, 정확도 m). 사용 가능한 자료인지 화면에서 확인할 수 있게 둔다.
    @Published private(set) var lastSignal: (speed: Double, accuracy: Double, age: TimeInterval)?
    @Published var lastMessage: String?

    private let model: AppModel
    private let manager = CLLocationManager()
    private var recorder = DrivingRecorder()
    /// 받은 위치가 이보다 오래됐으면 쓰지 않는다.
    private let maxSampleAge: TimeInterval = 5

    init(model: AppModel) {
        self.model = model
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
        manager.activityType = .automotiveNavigation
        manager.distanceFilter = kCLDistanceFilterNone
        manager.pausesLocationUpdatesAutomatically = false
        refreshPermission()
    }

    var isEnabled: Bool { model.data.measurementEnabled }

    /// 사용자가 '운전 기록 켜기'를 눌렀을 때만 위치 권한을 묻는다.
    func setEnabled(_ on: Bool) {
        model.setMeasurementEnabled(on)
        if on {
            if manager.authorizationStatus == .notDetermined {
                manager.requestWhenInUseAuthorization()
            } else {
                startIfPossible()
            }
        } else {
            stop()
        }
    }

    func appBecameActive() {
        refreshPermission()
        if isEnabled { startIfPossible() }
    }

    func appWentInactive() {
        ticker?.invalidate()
        ticker = nil
        // 화면이 꺼지거나 다른 앱으로 가면 위치가 들어오지 않는다. 주행은 잠시 끊긴 것으로 남는다.
        manager.stopUpdatingLocation()
        UIApplication.shared.isIdleTimerDisabled = false
    }

    func noteInteraction() { recorder.noteInteraction() }

    /// 시험용 샘플 주행을 같은 계산 규칙으로 재생한다. 기록은 '시험용 샘플'로 남고 점수·비교에 쓰지 않는다.
    func replaySample() {
        let r = DrivingRecorder(origin: .fixture)
        var trip: MeasuredTrip?
        for s in SampleDrive.samples(start: Date().addingTimeInterval(-400)) {
            for o in r.ingest(s) { if case let .tripEnded(t) = o { trip = t } }
        }
        if let t = trip, model.saveMeasuredTrip(t) {
            lastMessage = "샘플 주행을 기록했어요: \(Fmt.distance(t.distanceMeters)), 급가속 \(t.count(.hardAccel))회, 급감속 \(t.count(.hardBrake))회"
        }
    }

    private var ticker: Timer?

    private func startIfPossible() {
        guard permission == .allowed else { return }
        manager.startUpdatingLocation()
        ticker?.invalidate()
        ticker = Timer.scheduledTimer(withTimeInterval: 10, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.checkTime() }
        }
    }

    /// 멈춰 있어 위치가 드물게 와도 3분이 지나면 주행을 끝낸다.
    private func checkTime() {
        if let t = recorder.tick(now: Date()) {
            UIApplication.shared.isIdleTimerDisabled = false
            save(t)
        }
        live = recorder.live
    }

    private func stop() {
        manager.stopUpdatingLocation()
        ticker?.invalidate()
        ticker = nil
        if let t = recorder.flush(at: Date()) { save(t) }
        live = nil
        UIApplication.shared.isIdleTimerDisabled = false
    }

    private func refreshPermission() {
        switch manager.authorizationStatus {
        case .authorizedWhenInUse, .authorizedAlways: permission = .allowed
        case .denied: permission = .denied
        case .restricted: permission = .restricted
        default: permission = .notAsked
        }
        preciseLocation = manager.accuracyAuthorization == .fullAccuracy
    }

    private func handle(_ locations: [CLLocation]) {
        let now = Date()
        if let l = locations.last { lastSignal = (l.speed, l.horizontalAccuracy, now.timeIntervalSince(l.timestamp)) }
        for loc in locations where now.timeIntervalSince(loc.timestamp) <= maxSampleAge {
            let s = LocationSample(time: loc.timestamp, latitude: loc.coordinate.latitude, longitude: loc.coordinate.longitude,
                                   // 속도 정확도를 알려주지 않는 기기도 있어, 속도 값이 유효하면(0 이상) 쓴다.
                                   speed: loc.speed >= 0 ? loc.speed : -1, horizontalAccuracy: loc.horizontalAccuracy)
            lastSampleAt = loc.timestamp
            for o in recorder.ingest(s) {
                switch o {
                case .tripStarted:
                    // 기록 중에는 화면이 꺼지지 않게 둔다(화면이 꺼지면 위치가 끊긴다).
                    UIApplication.shared.isIdleTimerDisabled = true
                    lastMessage = "주행을 감지했어요. 기록을 시작해요."
                case let .tripEnded(t):
                    UIApplication.shared.isIdleTimerDisabled = false
                    save(t)
                }
            }
        }
        live = recorder.live
    }

    private func save(_ t: MeasuredTrip) {
        // 아주 짧은 이동(200m 미만)은 남기지 않는다.
        guard t.distanceMeters >= 200 else { return }
        if model.saveMeasuredTrip(t) {
            lastMessage = "주행 기록을 저장했어요. 직접 운전하셨는지 알려 주세요."
        }
    }
}

extension MeasurementController: CLLocationManagerDelegate {
    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        Task { @MainActor in
            self.refreshPermission()
            if self.isEnabled { self.startIfPossible() }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        Task { @MainActor in self.handle(locations) }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}
}
