import SwiftUI

struct BigButton: View {
    let title: String
    var systemImage: String?
    var enabled = true
    let action: () -> Void

    init(_ title: String, systemImage: String? = nil, enabled: Bool = true, action: @escaping () -> Void) {
        self.title = title; self.systemImage = systemImage; self.enabled = enabled; self.action = action
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                if let systemImage { Image(systemName: systemImage) }
                Text(title).multilineTextAlignment(.center)
            }
            .font(.agBody.weight(.bold))
            .frame(maxWidth: .infinity, minHeight: AG.buttonHeight)
            .padding(.horizontal, 12)
            .foregroundStyle(enabled ? AG.onPrimary : AG.textSub)
            .background(enabled ? AG.primary : AG.surfaceAlt, in: RoundedRectangle(cornerRadius: AG.radius, style: .continuous))
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

struct SecondaryButton: View {
    let title: String
    var systemImage: String?
    var enabled = true
    var role: ButtonRole?
    let action: () -> Void

    init(_ title: String, systemImage: String? = nil, enabled: Bool = true, role: ButtonRole? = nil, action: @escaping () -> Void) {
        self.title = title; self.systemImage = systemImage; self.enabled = enabled; self.role = role; self.action = action
    }

    var body: some View {
        Button(role: role, action: action) {
            HStack(spacing: 8) {
                if let systemImage { Image(systemName: systemImage) }
                Text(title).multilineTextAlignment(.center)
            }
            .font(.agBody.weight(.semibold))
            .frame(maxWidth: .infinity, minHeight: 56)
            .padding(.horizontal, 12)
            .foregroundStyle(!enabled ? AG.textSub : (role == .destructive ? AG.error : AG.primary))
            .background(AG.surface, in: RoundedRectangle(cornerRadius: AG.radius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: AG.radius, style: .continuous).stroke(AG.cardBorder, lineWidth: 2))
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

struct Card<Content: View>: View {
    var background: Color = AG.surface
    var border: Color = AG.cardBorder
    var borderWidth: CGFloat = 1.5
    @ViewBuilder var content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) { content }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(18)
            .background(background, in: RoundedRectangle(cornerRadius: AG.radius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: AG.radius, style: .continuous).stroke(border, lineWidth: borderWidth))
    }
}

/// 주의 안내 카드. 색만으로 구분하지 않도록 진한 테두리와 느낌표 아이콘을 함께 쓴다.
struct CautionCard<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        Card(background: AG.cautionContainer, border: AG.cautionBorder, borderWidth: 3) { content }
    }
}

/// 자료 출처 표시(예시·모의주행 등).
struct OriginTag: View {
    let text: String
    var body: some View {
        Text(text)
            .font(.agSub.weight(.semibold))
            .foregroundStyle(AG.textSub)
            .padding(.horizontal, 12).padding(.vertical, 6)
            .background(AG.surfaceAlt, in: Capsule())
            .accessibilityLabel("자료 출처: \(text)")
    }
}

struct SectionTitle: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.agTitle).foregroundStyle(AG.text).padding(.top, 8).accessibilityAddTraits(.isHeader)
    }
}

struct Screen<Content: View>: View {
    let title: String
    @ViewBuilder var content: Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) { content }
                .padding(.horizontal, AG.pad)
                .padding(.vertical, 12)
        }
        .background(AG.background.ignoresSafeArea())
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbarBackground(AG.background, for: .navigationBar)
    }
}

struct LabeledToggle: View {
    let title: String
    var detail: String?
    @Binding var isOn: Bool

    var body: some View {
        Toggle(isOn: $isOn) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.agBody).foregroundStyle(AG.text)
                if let detail { Text(detail).font(.agSub).foregroundStyle(AG.textSub) }
            }
        }
        .tint(AG.primary)
        .frame(minHeight: AG.minTouch)
    }
}

struct StatRow: View {
    let label: String
    let value: String
    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(label).font(.agSub).foregroundStyle(AG.textSub)
            Spacer()
            Text(value).font(.agBody.weight(.semibold)).foregroundStyle(AG.text).multilineTextAlignment(.trailing)
        }
        .accessibilityElement(children: .combine)
    }
}

extension Date {
    var agTime: String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "ko_KR")
        f.timeZone = AppTimeZone.seoul
        f.dateFormat = "a h:mm"
        return f.string(from: self)
    }

    var agDate: String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "ko_KR")
        f.timeZone = AppTimeZone.seoul
        f.dateFormat = "M월 d일 (E)"
        return f.string(from: self)
    }
}

enum AppTimeZone {
    static let seoul = TimeZone(identifier: "Asia/Seoul")!
}
