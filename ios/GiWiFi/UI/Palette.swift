import SwiftUI
import UIKit

/// 运行时配色。浅色 / 深色两套表面层级 + 可选主色，全部在代码里算。
struct Palette {
    static let accentKeys = ["blue", "gold", "violet", "green", "orange"]
    static let accentLabels = ["经典蓝", "学院金", "电光紫", "松针绿", "暖橙"]

    let dark: Bool
    let accentKey: String

    let bg: Color
    let card: Color
    let cardAlt: Color
    let stroke: Color
    let text: Color
    let textDim: Color
    let textFaint: Color

    let accent: Color
    let accentLight: Color
    let accentSoft: Color
    let accentSofter: Color
    let onAccent: Color

    let success: Color
    let successSoft: Color
    let danger: Color
    let dangerSoft: Color
    let warning: Color
    let warningSoft: Color

    let navBg: Color

    init(dark: Bool, accentKey: String, pureBlack: Bool = false) {
        self.dark = dark
        self.accentKey = accentKey

        if dark {
            bg = pureBlack ? .black : Color(hex: 0x080A0F)
            card = Color(hex: pureBlack ? 0x0C0C0E : 0x12151D)
            cardAlt = Color(hex: pureBlack ? 0x121214 : 0x171B25)
            stroke = Color(hex: pureBlack ? 0x222228 : 0x232936)
            text = Color(hex: 0xEDF0F6)
            textDim = Color(hex: 0x9AA3B2)
            textFaint = Color(hex: 0x69717F)
            navBg = Color(hex: pureBlack ? 0x08080A : 0x0E1117)
            success = Color(hex: 0x34D399)
            successSoft = Color(hex: 0x34D399).opacity(0.12)
            danger = Color(hex: 0xFF6B6B)
            dangerSoft = Color(hex: 0xFF6B6B).opacity(0.12)
            warning = Color(hex: 0xFFB020)
            warningSoft = Color(hex: 0xFFB020).opacity(0.12)
        } else {
            bg = Color(hex: 0xF2F3F7)
            card = .white
            cardAlt = Color(hex: 0xF7F8FA)
            stroke = Color(hex: 0xE5E7EE)
            text = Color(hex: 0x0B1220)
            textDim = Color(hex: 0x5A6472)
            textFaint = Color(hex: 0x98A1AE)
            navBg = .white
            success = Color(hex: 0x12885A)
            successSoft = Color(hex: 0x12885A).opacity(0.10)
            danger = Color(hex: 0xE0362C)
            dangerSoft = Color(hex: 0xE0362C).opacity(0.10)
            warning = Color(hex: 0xB86A00)
            warningSoft = Color(hex: 0xB86A00).opacity(0.10)
        }

        switch accentKey {
        case "gold":
            accent = Color(hex: dark ? 0xFFD24D : 0xE0AC00)
            accentLight = Color(hex: dark ? 0xFFE39B : 0xF4C542)
        case "violet":
            accent = Color(hex: dark ? 0x9B85FF : 0x6E4BF0)
            accentLight = Color(hex: dark ? 0xB9A9FF : 0x8E74FF)
        case "green":
            accent = Color(hex: dark ? 0x34D399 : 0x0E9B63)
            accentLight = Color(hex: dark ? 0x6EE7B7 : 0x35BE85)
        case "orange":
            accent = Color(hex: dark ? 0xFF8A5C : 0xEA6B1F)
            accentLight = Color(hex: dark ? 0xFFB08A : 0xF79150)
        default:
            accent = Color(hex: dark ? 0x3D9BFF : 0x007AFF)
            accentLight = Color(hex: dark ? 0x7CBBFF : 0x4DA3FF)
        }

        accentSoft = accent.opacity(dark ? 0.18 : 0.12)
        accentSofter = accent.opacity(dark ? 0.08 : 0.05)
        onAccent = UIColor(accent).isLight ? Color(hex: 0x16160C) : .white
    }

    static func accentColor(_ key: String, dark: Bool) -> Color {
        Palette(dark: dark, accentKey: key).accent
    }

    func tone(for status: OnlineStatus, online: Bool) -> Color {
        if online { return success }
        return status == .offline ? textDim : warning
    }
}

extension Color {
    init(hex: UInt32, alpha: Double = 1) {
        self.init(.sRGB,
                  red: Double((hex >> 16) & 0xFF) / 255,
                  green: Double((hex >> 8) & 0xFF) / 255,
                  blue: Double(hex & 0xFF) / 255,
                  opacity: alpha)
    }
}

extension UIColor {
    /// 用于决定主色上的文字该用深色还是白色，避免金黄底配白字看不清。
    var isLight: Bool {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        guard getRed(&r, green: &g, blue: &b, alpha: &a) else { return false }
        let luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return luminance > 0.62
    }
}
