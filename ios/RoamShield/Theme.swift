import SwiftUI
import UIKit

/// RoamShield colours. The same Material 3 teal palette as the Android app, with dark variants.
enum Palette {
    static let primary = Color(light: 0x006A6A, dark: 0x4CDADA)
    static let onPrimary = Color(light: 0xFFFFFF, dark: 0x003737)
    static let primaryContainer = Color(light: 0x9CF1F0, dark: 0x004F4F)
    static let onPrimaryContainer = Color(light: 0x002020, dark: 0x9CF1F0)

    static let error = Color(light: 0xBA1A1A, dark: 0xFFB4AB)
    static let errorContainer = Color(light: 0xFFDAD6, dark: 0x93000A)
    static let onErrorContainer = Color(light: 0x410002, dark: 0xFFDAD6)

    static let warning = Color(light: 0x8B5000, dark: 0xFFB870)
    static let warningContainer = Color(light: 0xFFDCBE, dark: 0x693C00)
    static let onWarningContainer = Color(light: 0x2C1600, dark: 0xFFDCBE)

    static let surface = Color(light: 0xF4FBFA, dark: 0x0E1515)
    static let surfaceContainerLow = Color(light: 0xEEF5F4, dark: 0x161D1D)
    static let surfaceContainer = Color(light: 0xE8EFEE, dark: 0x1A2121)
    static let surfaceContainerHigh = Color(light: 0xE3E9E9, dark: 0x242B2B)
    static let onSurface = Color(light: 0x161D1D, dark: 0xDDE4E3)
    static let onSurfaceVariant = Color(light: 0x3F4948, dark: 0xBEC9C8)
    static let outlineVariant = Color(light: 0xBEC9C8, dark: 0x3F4948)
}

enum Metrics {
    static let cardRadius: CGFloat = 20
    static let sheetRadius: CGFloat = 28
    static let chipRadius: CGFloat = 8
    static let screenPadding: CGFloat = 16
}

extension Color {
    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { traits in
            UIColor(rgb: traits.userInterfaceStyle == .dark ? dark : light)
        })
    }
}

extension UIColor {
    convenience init(rgb: UInt32) {
        self.init(
            red: CGFloat((rgb >> 16) & 0xFF) / 255,
            green: CGFloat((rgb >> 8) & 0xFF) / 255,
            blue: CGFloat(rgb & 0xFF) / 255,
            alpha: 1
        )
    }
}

// MARK: - Building blocks

/// A rounded Material card.
struct Card<Content: View>: View {
    var background: Color = Palette.surfaceContainerLow
    @ViewBuilder var content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            content
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
        .background(background, in: RoundedRectangle(cornerRadius: Metrics.cardRadius, style: .continuous))
    }
}

/// A round icon on a tinted background.
struct IconBadge: View {
    var systemName: String
    var foreground: Color = Palette.onPrimaryContainer
    var background: Color = Palette.primaryContainer
    var size: CGFloat = 44

    var body: some View {
        Image(systemName: systemName)
            .font(.system(size: size * 0.45, weight: .semibold))
            .foregroundStyle(foreground)
            .frame(width: size, height: size)
            .background(background, in: Circle())
            .accessibilityHidden(true)
    }
}

enum ChipKind {
    case blocked, warning, allowed, neutral

    var foreground: Color {
        switch self {
        case .blocked: return Palette.onErrorContainer
        case .warning: return Palette.onWarningContainer
        case .allowed: return Palette.onPrimaryContainer
        case .neutral: return Palette.onSurfaceVariant
        }
    }

    var background: Color {
        switch self {
        case .blocked: return Palette.errorContainer
        case .warning: return Palette.warningContainer
        case .allowed: return Palette.primaryContainer
        case .neutral: return Palette.surfaceContainerHigh
        }
    }
}

/// A small status label, like a Material assist chip.
struct Chip: View {
    var text: String
    var kind: ChipKind = .neutral
    var systemImage: String?

    var body: some View {
        HStack(spacing: 4) {
            if let systemImage {
                Image(systemName: systemImage).font(.caption2.weight(.bold))
            }
            Text(text).font(.caption.weight(.semibold))
        }
        .foregroundStyle(kind.foreground)
        .padding(.horizontal, 10)
        .padding(.vertical, 5)
        .background(kind.background, in: RoundedRectangle(cornerRadius: Metrics.chipRadius, style: .continuous))
    }
}

/// Filled, fully rounded button.
struct FilledButtonStyle: ButtonStyle {
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(Palette.onPrimary)
            .padding(.horizontal, 20)
            .padding(.vertical, 11)
            .background(Palette.primary.opacity(isEnabled ? 1 : 0.4), in: Capsule())
            .opacity(configuration.isPressed ? 0.85 : 1)
    }
}

/// Tonal, fully rounded button.
struct TonalButtonStyle: ButtonStyle {
    @Environment(\.isEnabled) private var isEnabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(Palette.onPrimaryContainer)
            .padding(.horizontal, 20)
            .padding(.vertical, 11)
            .background(Palette.primaryContainer.opacity(isEnabled ? 1 : 0.5), in: Capsule())
            .opacity(configuration.isPressed ? 0.85 : 1)
    }
}

extension ButtonStyle where Self == FilledButtonStyle {
    static var filled: FilledButtonStyle { FilledButtonStyle() }
}

extension ButtonStyle where Self == TonalButtonStyle {
    static var tonal: TonalButtonStyle { TonalButtonStyle() }
}

/// Screen background and list styling shared by every tab.
struct ScreenBackground: ViewModifier {
    func body(content: Content) -> some View {
        content
            .scrollContentBackground(.hidden)
            .background(Palette.surface.ignoresSafeArea())
    }
}

extension View {
    func screenBackground() -> some View { modifier(ScreenBackground()) }

    /// Row background for lists, so rows sit on cards like the Android app.
    func cardRow() -> some View { listRowBackground(Palette.surfaceContainerLow) }
}

extension Int64 {
    /// "10,000,000"
    var grouped: String { formatted(.number.grouping(.automatic)) }
}

extension Int {
    var grouped: String { formatted(.number.grouping(.automatic)) }
}
