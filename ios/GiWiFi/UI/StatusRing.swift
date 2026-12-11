import SwiftUI

/// 状态圆环：在线时满环渐变 + 呼吸光晕，认证中为转动的弧，离线为静态轨道。
struct StatusRing: View {
    let palette: Palette
    let tone: Color
    let busy: Bool
    let online: Bool
    let label: String
    let duration: String?
    var size: CGFloat = 216

    @State private var spin = false
    @State private var breathe = false

    private var lineWidth: CGFloat { 13 }

    var body: some View {
        ZStack {
            Circle()
                .stroke(palette.stroke.opacity(palette.dark ? 0.7 : 1), lineWidth: lineWidth)

            if online && !busy {
                Circle()
                    .trim(from: 0, to: 1)
                    .stroke(
                        AngularGradient(colors: [palette.accentLight, palette.accent, palette.accentLight],
                                        center: .center, startAngle: .degrees(-90),
                                        endAngle: .degrees(270)),
                        style: StrokeStyle(lineWidth: lineWidth, lineCap: .round)
                    )
                    .blur(radius: 8)
                    .opacity(breathe ? 0.55 : 0.28)
                    .scaleEffect(breathe ? 1.02 : 1.0)

                Circle()
                    .trim(from: 0, to: 1)
                    .stroke(
                        AngularGradient(colors: [palette.accentLight, palette.accent, palette.accentLight],
                                        center: .center, startAngle: .degrees(-90),
                                        endAngle: .degrees(270)),
                        style: StrokeStyle(lineWidth: lineWidth, lineCap: .round)
                    )
            }

            if busy {
                Circle()
                    .trim(from: 0, to: 0.22)
                    .stroke(
                        AngularGradient(colors: [palette.accent.opacity(0.1), palette.accent,
                                                 palette.accentLight],
                                        center: .center),
                        style: StrokeStyle(lineWidth: lineWidth, lineCap: .round)
                    )
                    .rotationEffect(.degrees(spin ? 360 : 0))
                    .animation(.linear(duration: 1.05).repeatForever(autoreverses: false),
                               value: spin)
            }

            if !online && !busy {
                Circle()
                    .trim(from: 0, to: 0.08)
                    .stroke(tone.opacity(0.55),
                            style: StrokeStyle(lineWidth: lineWidth, lineCap: .round))
                    .rotationEffect(.degrees(-90))
            }

            VStack(spacing: 6) {
                Text(label)
                    .font(.system(size: 27, weight: .semibold))
                    .foregroundStyle(online ? (palette.dark ? palette.text : tone) : palette.text)
                    .contentTransition(.opacity)

                // 时长只在真有时长时出现，避免待检测时出现 "--:--:--" 的噪声
                if let duration {
                    Text(duration)
                        .font(.system(size: 15, weight: .medium, design: .monospaced))
                        .foregroundStyle(palette.textDim)
                        .monospacedDigit()
                }

                Text(online ? "当前在线时长" : (busy ? "认证进行中" : "尚未认证"))
                    .font(.system(size: 11.5))
                    .foregroundStyle(palette.textFaint)
                    .padding(.top, 1)
            }
        }
        .frame(width: size, height: size)
        .onAppear {
            spin = true
            withAnimation(.easeInOut(duration: 2.4).repeatForever(autoreverses: true)) {
                breathe = true
            }
        }
    }
}
