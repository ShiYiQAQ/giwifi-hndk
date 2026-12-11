import SwiftUI
import UIKit

/// 记录页：最近 50 条认证记录，支持复制与清空。
struct LogsView: View {
    @ObservedObject var state: AppState
    let palette: Palette

    @State private var showClearConfirm = false
    @State private var copied = false

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 16) {
                VStack(alignment: .leading, spacing: 5) {
                    HStack(alignment: .center) {
                        Text("记录")
                            .font(.system(size: 25, weight: .bold))
                            .foregroundStyle(palette.text)
                        Pill(text: "\(state.logs.count)", fg: palette.textDim,
                             bg: palette.cardAlt, size: 11)
                        Spacer()
                        if !state.logs.isEmpty {
                            Button {
                                UIPasteboard.general.string = plainText
                                copied = true
                                DispatchQueue.main.asyncAfter(deadline: .now() + 1.6) {
                                    copied = false
                                }
                            } label: {
                                Text(copied ? "已复制" : "复制全部")
                                    .font(.system(size: 12, weight: .medium))
                                    .foregroundStyle(palette.accent)
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    Text("最多保留最近 50 条，仅记录结果与提示")
                        .font(.system(size: 12.5))
                        .foregroundStyle(palette.textDim)
                }
                .padding(.horizontal, 20)
                .padding(.top, 8)

                if state.logs.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: "tray")
                            .font(.system(size: 26, weight: .light))
                            .foregroundStyle(palette.textFaint)
                        Text("还没有认证记录")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(palette.textDim)
                        Text("完成一次认证后，结果会出现在这里")
                            .font(.system(size: 11.5))
                            .foregroundStyle(palette.textFaint)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 54)
                    .background(
                        RoundedRectangle(cornerRadius: 22, style: .continuous)
                            .fill(palette.card)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 22, style: .continuous)
                            .strokeBorder(palette.stroke, lineWidth: 1)
                    )
                    .padding(.horizontal, 16)
                } else {
                    Card(palette: palette, padding: 16) {
                        VStack(alignment: .leading, spacing: 0) {
                            ForEach(Array(state.logs.enumerated()), id: \.element.id) { index, entry in
                                if index > 0 { Hairline(palette: palette) }
                                LogRow(palette: palette, entry: entry)
                            }
                        }
                    }
                    .padding(.horizontal, 16)

                    Button {
                        showClearConfirm = true
                    } label: {
                        Text("清空记录")
                    }
                    .buttonStyle(SecondaryButtonStyle(palette: palette))
                    .padding(.horizontal, 16)
                }
            }
            .padding(.bottom, 24)
        }
        .background(palette.bg)
        .confirmationDialog("清空全部认证记录？", isPresented: $showClearConfirm,
                            titleVisibility: .visible) {
            Button("清空", role: .destructive) { state.clearLogs() }
            Button("取消", role: .cancel) {}
        } message: {
            Text("清空后无法恢复")
        }
    }

    private var plainText: String {
        state.logs.map { entry in
            let time = LogRow.timeText(entry.date)
            let result = entry.success ? "成功" : "失败"
            return "\(time) · \(entry.device) · \(result) · \(entry.message)"
        }.joined(separator: "\n")
    }
}
