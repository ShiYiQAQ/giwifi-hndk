import SwiftUI

/// 标准卡片：圆角 22、1pt 描边、极轻阴影，与安卓端完全一致的层级。
struct Card<Content: View>: View {
    let palette: Palette
    var padding: CGFloat = 18
    let content: Content

    init(palette: Palette, padding: CGFloat = 18, @ViewBuilder content: () -> Content) {
        self.palette = palette
        self.padding = padding
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) { content }
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .fill(palette.card)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .strokeBorder(palette.stroke, lineWidth: 1)
            )
            .shadow(color: Color.black.opacity(palette.dark ? 0.45 : 0.05),
                    radius: 12, x: 0, y: 4)
    }
}

/// 分组标题。
struct SectionLabel: View {
    let palette: Palette
    let text: String

    var body: some View {
        Text(text)
            .font(.system(size: 12.5, weight: .semibold))
            .foregroundStyle(palette.textFaint)
            .padding(.leading, 6)
            .padding(.bottom, 8)
    }
}

/// 胶囊标签。
struct Pill: View {
    let text: String
    let fg: Color
    let bg: Color
    var size: CGFloat = 12

    var body: some View {
        Text(text)
            .font(.system(size: size, weight: .medium))
            .foregroundStyle(fg)
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background(Capsule().fill(bg))
    }
}

/// 信息行：左标题右值，值可选强调色。
struct InfoRow: View {
    let palette: Palette
    let title: String
    let value: String
    var mono = false
    var tone: Color?

    var body: some View {
        HStack(spacing: 12) {
            Text(title)
                .font(.system(size: 13))
                .foregroundStyle(palette.textDim)
            Spacer(minLength: 8)
            Text(value)
                .font(mono ? .system(size: 12.5, design: .monospaced)
                           : .system(size: 13, weight: .medium))
                .foregroundStyle(tone ?? palette.text)
                .multilineTextAlignment(.trailing)
                .lineLimit(2)
                .truncationMode(.middle)
        }
        .padding(.vertical, 9)
    }
}

/// 1pt 分隔线。
struct Hairline: View {
    let palette: Palette
    var inset: CGFloat = 0

    var body: some View {
        Rectangle()
            .fill(palette.stroke)
            .frame(height: 1)
            .padding(.leading, inset)
    }
}

/// 主操作按钮：主色渐变、按下轻微缩放。
struct PrimaryButtonStyle: ButtonStyle {
    let palette: Palette
    var enabled = true

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 15.5, weight: .semibold))
            .foregroundStyle(palette.onAccent)
            .frame(maxWidth: .infinity)
            .frame(height: 52)
            .background(
                RoundedRectangle(cornerRadius: 17, style: .continuous)
                    .fill(LinearGradient(colors: [palette.accentLight, palette.accent],
                                         startPoint: .topLeading, endPoint: .bottomTrailing))
                    .opacity(enabled ? 1 : 0.45)
            )
            .shadow(color: palette.accent.opacity(enabled ? 0.35 : 0), radius: 14, y: 6)
            .scaleEffect(configuration.isPressed ? 0.975 : 1)
            .animation(.spring(response: 0.28, dampingFraction: 0.7),
                       value: configuration.isPressed)
    }
}

/// 次操作按钮：描边、透明底。
struct SecondaryButtonStyle: ButtonStyle {
    let palette: Palette
    var enabled = true

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 14, weight: .medium))
            .foregroundStyle(enabled ? palette.text : palette.textFaint)
            .frame(maxWidth: .infinity)
            .frame(height: 46)
            .background(
                RoundedRectangle(cornerRadius: 15, style: .continuous)
                    .fill(palette.cardAlt)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 15, style: .continuous)
                    .strokeBorder(palette.stroke, lineWidth: 1)
            )
            .opacity(enabled ? 1 : 0.6)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
    }
}

/// 危险次操作按钮：红色描边，用于下线等会立刻断网的动作。
struct DangerOutlineButtonStyle: ButtonStyle {
    let palette: Palette
    var enabled = true

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 14, weight: .medium))
            .foregroundStyle(palette.danger)
            .frame(maxWidth: .infinity)
            .frame(height: 46)
            .background(
                RoundedRectangle(cornerRadius: 15, style: .continuous)
                    .fill(palette.danger.opacity(0.08))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 15, style: .continuous)
                    .strokeBorder(palette.danger.opacity(0.32), lineWidth: 1)
            )
            .opacity(enabled ? 1 : 0.55)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
    }
}

/// 设置里的可点行。
struct ChevronRow: View {
    let palette: Palette
    let title: String
    let value: String?
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Text(title)
                    .font(.system(size: 14))
                    .foregroundStyle(palette.text)
                Spacer(minLength: 8)
                if let value {
                    Text(value)
                        .font(.system(size: 13))
                        .foregroundStyle(palette.textDim)
                        .lineLimit(1)
                }
                Image(systemName: "chevron.right")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(palette.textFaint)
            }
            .padding(.vertical, 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
