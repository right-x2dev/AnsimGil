import Foundation

public enum AppTime {
    /// 한국 시연 자료는 Asia/Seoul로 고정한다.
    public static let seoul = TimeZone(identifier: "Asia/Seoul")!

    public static var calendar: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.timeZone = seoul
        c.locale = Locale(identifier: "ko_KR")
        return c
    }

    /// 주어진 날짜(서울 기준)의 시·분 시각.
    public static func date(on day: Date, hour: Int, minute: Int) -> Date {
        let cal = calendar
        var comps = cal.dateComponents([.year, .month, .day], from: day)
        comps.hour = hour; comps.minute = minute; comps.second = 0
        return cal.date(from: comps) ?? day
    }
}

/// 일출·일몰 계산. 날씨 서비스 없이 날짜와 위치로 직접 계산한다(오차 수 분).
/// 출처: U.S. Naval Observatory, Almanac for Computers(1990)의 일출·일몰 근사식.
public enum SunCalculator {
    public struct Location: Sendable {
        public var latitude: Double
        public var longitude: Double
        public var name: String
        public init(latitude: Double, longitude: Double, name: String) {
            self.latitude = latitude; self.longitude = longitude; self.name = name
        }
    }

    /// 서울시청 기준.
    public static let seoul = Location(latitude: 37.5665, longitude: 126.9780, name: "서울")

    public static func sunrise(on day: Date, at loc: Location = seoul, timeZone: TimeZone = AppTime.seoul) -> Date? {
        compute(day: day, loc: loc, rising: true, timeZone: timeZone)
    }

    public static func sunset(on day: Date, at loc: Location = seoul, timeZone: TimeZone = AppTime.seoul) -> Date? {
        compute(day: day, loc: loc, rising: false, timeZone: timeZone)
    }

    private static func compute(day: Date, loc: Location, rising: Bool, timeZone: TimeZone) -> Date? {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = timeZone
        guard let n = cal.ordinality(of: .day, in: .year, for: day) else { return nil }
        let rad = Double.pi / 180
        let zenith = 90.833
        let lngHour = loc.longitude / 15
        let t = Double(n) + ((rising ? 6 : 18) - lngHour) / 24
        let m = 0.9856 * t - 3.289
        var l = m + 1.916 * sin(m * rad) + 0.020 * sin(2 * m * rad) + 282.634
        l = l.truncatingRemainder(dividingBy: 360); if l < 0 { l += 360 }
        var ra = atan(0.91764 * tan(l * rad)) / rad
        ra = ra.truncatingRemainder(dividingBy: 360); if ra < 0 { ra += 360 }
        ra += floor(l / 90) * 90 - floor(ra / 90) * 90
        ra /= 15
        let sinDec = 0.39782 * sin(l * rad)
        let cosDec = cos(asin(sinDec))
        let cosH = (cos(zenith * rad) - sinDec * sin(loc.latitude * rad)) / (cosDec * cos(loc.latitude * rad))
        guard cosH >= -1, cosH <= 1 else { return nil }
        var h = rising ? 360 - acos(cosH) / rad : acos(cosH) / rad
        h /= 15
        let localMean = h + ra - 0.06571 * t - 6.622
        var ut = (localMean - lngHour).truncatingRemainder(dividingBy: 24); if ut < 0 { ut += 24 }
        let offsetHours = Double(timeZone.secondsFromGMT(for: day)) / 3600
        var local = (ut + offsetHours).truncatingRemainder(dividingBy: 24); if local < 0 { local += 24 }
        let start = cal.startOfDay(for: day)
        return start.addingTimeInterval(local * 3600)
    }
}

/// 날씨·해 시각. 표시할 때 Asia/Seoul로 바꾼다.
public struct WeatherInfo: Sendable {
    public var sunrise: Date
    public var sunset: Date
    /// 비·눈이 예상되는 시간대의 시작 시각(1시간 단위).
    public var precipitationHours: [Date]
    public var observedAt: Date
    /// 비·눈 자료가 예시인지.
    public var isExample: Bool
    /// 해 시각을 직접 계산했는지(아니면 예시 값).
    public var sunIsCalculated: Bool

    public init(sunrise: Date, sunset: Date, precipitationHours: [Date], observedAt: Date, isExample: Bool, sunIsCalculated: Bool = false) {
        self.sunrise = sunrise; self.sunset = sunset; self.precipitationHours = precipitationHours
        self.observedAt = observedAt; self.isExample = isExample; self.sunIsCalculated = sunIsCalculated
    }
}

public enum DepartureAdvice: Sendable, Equatable {
    /// 해 지기 30분 전까지 도착.
    case fine(target: Date)
    /// 일찍 출발하면 해 지기 전 도착 가능.
    case leaveEarlier(recommended: Date, minutesEarlier: Int)
    /// 해 뜨기 전 출발. 해 뜬 뒤 출발을 권함.
    case leaveLater(recommended: Date)
    /// 권장 시각이 이미 지남. 과거에 출발하라고 하지 않는다.
    case tooLateToday
    /// 날씨·해 시각 자료가 없거나 오래됨. 맑음으로 가정하지 않는다.
    case noWeather(reason: String)
}

public struct DepartureResult: Sendable {
    public var planned: Date
    public var arrival: Date
    public var advice: DepartureAdvice
    /// 주행 시간과 겹치는 비·눈 예보 시간. 날씨 자료가 없으면 nil.
    public var precipitationDuringTrip: [Date]?
    public var weatherIsExample: Bool
    public var sunIsCalculated: Bool
    public var weatherObservedAt: Date?

    /// 비·눈이 주행과 겹치면 운전 자제를 권한다(노션 2번: 비·눈 예보 날 운전 자제 알림).
    public var suggestHoldOff: Bool { !(precipitationDuringTrip ?? []).isEmpty }
}

/// 출발 추천. 도착 예정 = 출발 + 경로 소요시간. 목표 도착 = 일몰 30분 전.
public enum DepartureAdvisor {
    public static let targetBeforeSunset: TimeInterval = 30 * 60
    public static let maxWeatherAge: TimeInterval = 6 * 3600

    public static func advise(planned: Date, routeMinutes: Int, weather: WeatherInfo?, now: Date,
                              unavailableReason: String = "날씨 정보를 가져오지 못했어요") -> DepartureResult {
        let routeSeconds = TimeInterval(routeMinutes * 60)
        let arrival = planned.addingTimeInterval(routeSeconds)
        guard let w = weather else {
            return DepartureResult(planned: planned, arrival: arrival, advice: .noWeather(reason: unavailableReason),
                                   precipitationDuringTrip: nil, weatherIsExample: false, sunIsCalculated: false, weatherObservedAt: nil)
        }
        if now.timeIntervalSince(w.observedAt) > maxWeatherAge {
            return DepartureResult(planned: planned, arrival: arrival, advice: .noWeather(reason: "날씨 정보를 가져오지 못했어요"),
                                   precipitationDuringTrip: nil, weatherIsExample: w.isExample, sunIsCalculated: w.sunIsCalculated,
                                   weatherObservedAt: w.observedAt)
        }
        let target = w.sunset.addingTimeInterval(-targetBeforeSunset)
        let advice: DepartureAdvice
        if planned < w.sunrise {
            advice = .leaveLater(recommended: w.sunrise)
        } else if arrival <= target {
            advice = .fine(target: target)
        } else {
            let recommended = target.addingTimeInterval(-routeSeconds)
            if recommended < now || recommended < w.sunrise {
                advice = .tooLateToday
            } else {
                advice = .leaveEarlier(recommended: recommended, minutesEarlier: Int(planned.timeIntervalSince(recommended) / 60))
            }
        }
        let rain = w.precipitationHours.filter { start in start < arrival && start.addingTimeInterval(3600) > planned }
        return DepartureResult(planned: planned, arrival: arrival, advice: advice, precipitationDuringTrip: rain,
                               weatherIsExample: w.isExample, sunIsCalculated: w.sunIsCalculated, weatherObservedAt: w.observedAt)
    }
}

/// 30초 컨디션 체크. 사용자 입력이며 자동 진단으로 표시하지 않는다.
public enum ConditionQuestion: String, Codable, CaseIterable, Sendable {
    case sleep, body, dizzy

    public var text: String {
        switch self {
        case .sleep: "잠은 충분히 주무셨나요?"
        case .body: "오늘 몸 상태는 어떤가요?"
        case .dizzy: "졸리거나 어지럽지는 않나요?"
        }
    }

    public var options: [String] {
        switch self {
        case .sleep: ["충분히 잤어요", "조금 부족해요", "많이 부족해요"]
        case .body: ["좋아요", "보통이에요", "불편해요"]
        case .dizzy: ["괜찮아요", "조금 그래요", "졸리거나 어지러워요"]
        }
    }
}

public struct ConditionCheck: Codable, Identifiable, Hashable, Sendable {
    public var id: String
    public var date: Date
    /// 질문별 선택 번호(0=가장 좋음). 답하지 않은 질문은 빠진다.
    public var answers: [ConditionQuestion: Int]
    public var skipped: Bool
    public var origin: DataOrigin

    public init(id: String = UUID().uuidString, date: Date, answers: [ConditionQuestion: Int], skipped: Bool) {
        self.id = id; self.date = date; self.answers = answers; self.skipped = skipped; self.origin = .selfReported
    }

    /// 불편하다는 응답이 하나라도 있으면 휴식·출발 미루기를 제안한다. '운전 가능' 판정은 하지 않는다.
    public var suggestRest: Bool {
        !skipped && answers.contains { q, a in a == 2 || (q == .dizzy && a >= 1) }
    }
}
