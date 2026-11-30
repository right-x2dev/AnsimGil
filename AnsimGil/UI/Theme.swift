import SwiftUI

/// '따뜻하고 친근하게' 디자인 토큰(안드로이드 시제품과 같은 색). 다크 모드에도 대비를 유지한다.
enum AG {
    static let background = Color(light: 0xFBF6EE, dark: 0x1C1A17)
    static let surface = Color(light: 0xFFFFFF, dark: 0x2A2723)
    static let surfaceAlt = Color(light: 0xEFE6D8, dark: 0x37322C)
    static let primary = Color(light: 0x1F5F5B, dark: 0x6FB8B1)
    static let onPrimary = Color(light: 0xFFFFFF, dark: 0x0E2422)
    static let primaryContainer = Color(light: 0xDCEBE7, dark: 0x21403D)
    static let text = Color(light: 0x2B2420, dark: 0xF3ECE3)
    static let textSub = Color(light: 0x5E534A, dark: 0xC9BEB2)
    static let caution = Color(light: 0x9A3A0B, dark: 0xFFB58A)
    static let cautionContainer = Color(light: 0xFDE7D3, dark: 0x4A2A16)
    static let cautionBorder = Color(light: 0xC2410C, dark: 0xF08A4B)
    static let error = Color(light: 0xB3261E, dark: 0xF2B8B5)
    static let road = Color(light: 0xD5DDD2, dark: 0x4A524A)
    static let routeBase = Color(light: 0x8A7B6B, dark: 0xB9AC9C)
    static let routeDetour = Color(light: 0x1F5F5B, dark: 0x6FB8B1)
    static let mapBackground = Color(light: 0xEEF3EC, dark: 0x232923)
    static let cardBorder = Color(light: 0xEADFCF, dark: 0x463F37)
    static let warm = Color(light: 0xFFF1E2, dark: 0x3A2E22)

    static let buttonHeight: CGFloat = 60
    static let minTouch: CGFloat = 48
    static let radius: CGFloat = 20
    static let pad: CGFloat = 20
}

extension Color {
    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { trait in
            let v = trait.userInterfaceStyle == .dark ? dark : light
            return UIColor(red: CGFloat((v >> 16) & 0xFF) / 255, green: CGFloat((v >> 8) & 0xFF) / 255,
                           blue: CGFloat(v & 0xFF) / 255, alpha: 1)
        })
    }
}

/// 본문 기본 크기는 20pt 전후, 핵심 안내는 크게. 모두 다이내믹 타입으로 커진다.
extension Font {
    static let agBody = Font.title3
    static let agSub = Font.body
    static let agTitle = Font.title2.weight(.bold)
    static let agHeadline = Font.title.weight(.bold)
    static let agHuge = Font.largeTitle.weight(.heavy)
}
