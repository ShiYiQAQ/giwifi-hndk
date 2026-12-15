import Foundation
import SwiftUI

/// 状态圆环：在线时满环渐变 + 呼吸光晕，认证中为转动的弧，离线为静态轨道。
///
/// 旋转与呼吸用 `TimelineView(.animation)` 按时间连续计算：如果只靠 `@State` 切换
/// 并附带 repeatForever 动画，认证中才出现的转弧会拿到“已经切换过”的状态而静止。
struct StatusRing: View {
    let palette: Palette
    let tone: Color
    let busy: Bool
    let online: Bool
    let label: String
    let duration: String?
    var size: CGFloat = 216

    private var lineWidth: CGFloat { 13 }

    var body: some View {
        ZStack {
            Circle()
                .stroke(palette.stroke.opacity(palette.dark ? 0.7 : 1), lineWidth: lineWidth)

            if online && !busy {
                TimelineView(.animation) { context in
                    let phase = StatusRing.breathPhase(context.date)
                    ZStack {
                        Circle()
                            .trim(from: 0, to: 1)
                            .stroke(
                                AngularGradient(colors: [palette.accentLight, palette.accent, palette.accentLight],
                                                center: .center, startAngle: .degrees(-90),
                                                endAngle: .degrees(270)),
                                style: StrokeStyle(lineWidth: lineWidth, lineCap: .round)
                            )
                            .blur(radius: 8)
                            .opacity(0.28 + 0.27 * phase)
                            .scaleEffect(1.0 + 0.02 * phase)

                        Circle()
                            .trim(from: 0, to: 1)
                            .stroke(
                                AngularGradient(colors: [palette.accentLight, palette.accent, palette.accentLight],
                                                center: .center, startAngle: .degrees(-90),
                                                endAngle: .degrees(270)),
                                style: StrokeStyle(lineWidth: lineWidth, lineCap: .round)
                            )
                    }
                }
            }

            if busy {
                TimelineView(.animation) { context in
                    Circle()
                        .trim(from: 0, to: 0.22)
                        .stroke(
                            AngularGradient(colors: [palette.accent.opacity(0.1), palette.accent,
                                                     palette.accentLight],
                                            center: .center),
                            style: StrokeStyle(lineWidth: lineWidth, lineCap: .round)
                        )
                        .rotationEffect(.degrees(-90 + StatusRing.spinAngle(context.date)))
                }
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
    }

    /// 认证中弧线角度：1.05 秒转一圈。
    private static func spinAngle(_ date: Date) -> Double {
        let period = 1.05
        let t = date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: period)
        return (t / period) * 360
    }

    /// 在线光晕呼吸相位 0…1，周期 4.8 秒往返。
    private static func breathPhase(_ date: Date) -> Double {
        let period = 4.8
        let t = date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: period)
        return 0.5 - 0.5 * cos(t / period * 2 * .pi)
    }
}
