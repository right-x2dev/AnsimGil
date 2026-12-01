import AnsimGilCore
import SwiftUI

@main
struct AnsimGilApp: App {
    @StateObject private var model: AppModel
    @StateObject private var audio: AudioService
    @StateObject private var trip: TripController
    @StateObject private var measurement: MeasurementController
    @StateObject private var demo: DemoDirector
    @Environment(\.scenePhase) private var scenePhase

    init() {
        let m = AppModel()
        let a = AudioService()
        a.clipLookup = { [weak m] phrase, id in m?.voiceClip(for: phrase, profileId: id) }
        _model = StateObject(wrappedValue: m)
        _audio = StateObject(wrappedValue: a)
        _measurement = StateObject(wrappedValue: MeasurementController(model: m))
        let t = TripController(model: m, audio: a)
        _trip = StateObject(wrappedValue: t)
        _demo = StateObject(wrappedValue: DemoDirector(model: m, trip: t, audio: a))
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(model)
                .environmentObject(audio)
                .environmentObject(trip)
                .environmentObject(measurement)
                .environmentObject(demo)
                .task { if DemoDirector.requestedAtLaunch, model.data.onboarded { await demo.run() } }
                .tint(AG.primary)
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                measurement.appBecameActive()
            } else {
                // 홈 이동·화면 잠금·전화: 모의주행을 멈추고, 돌아오면 사용자가 직접 다시 출발한다.
                if !demo.running { trip.onAppBackground() }
                if phase == .background { measurement.appWentInactive() }
            }
        }
    }
}

struct RootView: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var trip: TripController
    @EnvironmentObject var measurement: MeasurementController

    var body: some View {
        Group {
            if model.data.onboarded {
                MainTabs()
            } else {
                OnboardingView()
            }
        }
        // 운전 중 이 앱 화면 조작만 센다(휴대폰 미사용 항목). 다른 앱 사용은 알 수 없다.
        .simultaneousGesture(TapGesture().onEnded { measurement.noteInteraction() })
        .fullScreenCover(isPresented: $model.showDrive) {
            DriveView()
        }
        .alert("알림", isPresented: Binding(get: { model.saveError != nil || model.loadWarning != nil },
                                         set: { if !$0 { model.saveError = nil; model.loadWarning = nil } })) {
            Button("확인", role: .cancel) {}
        } message: {
            Text(model.saveError ?? model.loadWarning ?? "")
        }
    }
}

struct MainTabs: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        TabView(selection: $model.tab) {
            NavigationStack(path: $model.homePath) {
                HomeView()
                    .navigationDestination(for: HomeRoute.self) { route in
                        switch route {
                        case .destination: DestinationView()
                        case .zones: ZoneListView(onEdit: { model.homePath.append(.zoneEdit($0)) })
                        case let .zoneEdit(id): ZoneEditView(zoneId: id)
                        case .compare: CompareView()
                        case .departure: DepartureView()
                        }
                    }
            }
            .tabItem { Label("홈", systemImage: "house.fill") }
            .tag(AppTab.home)

            NavigationStack { HistoryView() }
                .tabItem { Label("내 기록", systemImage: "chart.bar.fill") }
                .tag(AppTab.history)

            NavigationStack { FamilyView() }
                .tabItem { Label("가족 공유", systemImage: "person.2.fill") }
                .tag(AppTab.family)

            NavigationStack(path: $model.morePath) {
                MoreView()
                    .navigationDestination(for: MoreRoute.self) { route in
                        switch route {
                        case .voice: VoiceView()
                        case .pledges: PledgesView()
                        case .subscription: SubscriptionView()
                        case .benefits: BenefitsView()
                        case .parking: ParkingView()
                        case .store: StoreView()
                        case .settings: SettingsView()
                        case .zones: ZoneListView(onEdit: { model.morePath.append(.zoneEdit($0)) })
                        case let .zoneEdit(id): ZoneEditView(zoneId: id)
                        case .education: EducationView()
                        }
                    }
            }
            .tabItem { Label("더보기", systemImage: "ellipsis.circle.fill") }
            .tag(AppTab.more)
        }
    }
}

struct OnboardingView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                Image(systemName: "car.side.fill")
                    .font(.system(size: 64))
                    .foregroundStyle(AG.primary)
                    .padding(.top, 40)
                    .accessibilityHidden(true)
                Text("안심길").font(.agHuge).foregroundStyle(AG.text)
                Text("부담되는 길은 미리 알고,\n다음 외출은 조금 더 여유 있게").font(.agTitle).foregroundStyle(AG.text)
                Card {
                    Label("어려운 교차로를 등록하면 피해 가는 길을 보여드려요", systemImage: "point.topleft.down.to.point.bottomright.curvepath")
                    Label("회전하기 전에 주변을 살피도록 미리 알려드려요", systemImage: "speaker.wave.2.fill")
                    Label("가족에게 보낼 내용은 직접 고르세요", systemImage: "hand.raised.fill")
                }
                .font(.agBody)
                .foregroundStyle(AG.text)
                Text("로그인 없이 바로 시작할 수 있어요.")
                    .font(.agSub).foregroundStyle(AG.textSub)
                BigButton("시작하기", systemImage: "play.fill") { model.finishOnboarding() }
            }
            .padding(AG.pad)
        }
        .background(AG.background.ignoresSafeArea())
    }
}
