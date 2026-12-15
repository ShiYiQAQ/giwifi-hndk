import Combine
import SwiftUI

/// 状态页：圆环状态、账号、主操作、结果横幅、连接信息与最近记录。
struct StatusView: View {
    @ObservedObject var state: AppState
    let palette: Palette

    /// 每秒推进一次，让在线时长像秒表一样跳动。
    @State private var now = Date()
    @State private var confirmLogout = false
    private let clock = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    private var online: Bool { state.onlineStatus == .online }
    private var tone: Color {
        if state.busy { return palette.accent }
        if state.loggingOut { return palette.danger }
        switch state.onlineStatus {
        case .online: return palette.success
        case .offline: return palette.textDim
        case .unknown: return palette.warning
        }
    }

    private var statusLabel: String {
        if state.cancelling { return "正在停止" }
        if state.loggingOut { return "正在下线" }
        if state.busy { return "认证中" }
        switch state.onlineStatus {
        case .online: return "已在线"
        case .offline: return "未在线"
        case .unknown: return "待检测"
        }
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 14) {
                header
                    .padding(.horizontal, 20)
                    .padding(.top, 8)

                Card(palette: palette, padding: 20) {
                    VStack(spacing: 16) {
                        StatusRing(palette: palette, tone: tone,
                                   busy: state.busy, online: online,
                                   label: statusLabel,
                                   duration: state.loggingOut ? nil : state.liveDuration(at: now))

                        HStack(spacing: 8) {
                            Circle()
                                .fill(tone)
                                .frame(width: 7, height: 7)
                                .shadow(color: tone.opacity(0.7), radius: 5)
                            Text(state.settings.username.isEmpty
                                 ? "未填写账号" : state.settings.username)
                                .font(.system(size: 13.5, weight: .medium))
                                .foregroundStyle(palette.text)
                                .lineLimit(1)
                            Text("·")
                                .foregroundStyle(palette.textFaint)
                            Text(state.settings.profile.label)
                                .font(.system(size: 12.5))
                                .foregroundStyle(palette.textDim)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 4)
                }
                .padding(.horizontal, 16)

                if let message = state.bannerMessage {
                    banner(message)
                        .padding(.horizontal, 16)
                }

                VStack(spacing: 10) {
                    if state.busy {
                        Button(action: { state.cancel() }) {
                            Text(state.cancelling ? "正在停止…" : "停止认证")
                        }
                        .buttonStyle(PrimaryButtonStyle(palette: palette))
                        .disabled(state.cancelling)
                    } else {
                        Button(action: { state.login() }) {
                            HStack(spacing: 8) {
                                Image(systemName: "bolt.fill")
                                    .font(.system(size: 13, weight: .bold))
                                Text(online ? "重新认证" : "一键认证")
                            }
                        }
                        .buttonStyle(PrimaryButtonStyle(palette: palette, enabled: state.canLogin))
                        .disabled(!state.canLogin)

                        if state.canLogin == false && state.settings.username.isEmpty {
                            Text("请先在「设置」填写校园网上网账号")
                                .font(.system(size: 11.5))
                                .foregroundStyle(palette.textFaint)
                                .frame(maxWidth: .infinity)
                        }
                    }

                    Button {
                        Task { await state.checkOnline() }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "arrow.triangle.2.circlepath")
                                .font(.system(size: 11.5, weight: .semibold))
                            Text("检测在线状态")
                        }
                    }
                    .buttonStyle(SecondaryButtonStyle(palette: palette, enabled: !state.busy && !state.loggingOut))
                    .disabled(state.busy || state.loggingOut)

                    if online || state.loggingOut {
                        Button(role: .destructive) {
                            confirmLogout = true
                        } label: {
                            HStack(spacing: 6) {
                                if state.loggingOut {
                                    ProgressView()
                                        .controlSize(.mini)
                                        .tint(palette.danger)
                                } else {
                                    Image(systemName: "power")
                                        .font(.system(size: 11.5, weight: .semibold))
                                }
                                Text(state.loggingOut ? "正在下线…" : "下线")
                            }
                        }
                        .buttonStyle(DangerOutlineButtonStyle(palette: palette,
                                                              enabled: !state.loggingOut && !state.busy))
                        .disabled(state.loggingOut || state.busy)
                        .confirmationDialog("下线当前设备？", isPresented: $confirmLogout,
                                            titleVisibility: .visible) {
                            Button("确认下线", role: .destructive) {
                                Task { await state.logout() }
                            }
                            Button("取消", role: .cancel) {}
                        } message: {
                            Text("下线后本机将立即断网，需要重新认证才能恢复上网。")
                        }
                    }
                }
                .padding(.horizontal, 16)

                if let progress = state.progressMessage {
                    HStack(spacing: 8) {
                        ProgressView()
                            .controlSize(.mini)
                            .tint(palette.accent)
                        Text(progress)
                            .font(.system(size: 12))
                            .foregroundStyle(palette.textDim)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 2)
                }

                infoCard
                    .padding(.horizontal, 16)

                recentCard
                    .padding(.horizontal, 16)
            }
            .padding(.bottom, 22)
        }
        .scrollBounceBehavior(.basedOnSize)
        .background(palette.bg)
        .onReceive(clock) { now = $0 }
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .center) {
                Text("GiWiFi")
                    .font(.system(size: 25, weight: .bold))
                    .foregroundStyle(palette.text)
                Pill(text: "校园网认证", fg: palette.accent, bg: palette.accentSoft, size: 11)
                Spacer()
                Image(systemName: "wifi")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(online ? palette.success : palette.textFaint)
            }
            Text("河南地矿职业学院 · 校园网认证")
                .font(.system(size: 12.5))
                .foregroundStyle(palette.textDim)
        }
    }

    private func banner(_ message: String) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: state.bannerSuccess ? "checkmark.circle.fill" : "exclamationmark.triangle.fill")
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(state.bannerSuccess ? palette.success : palette.danger)
                .padding(.top, 1)
            Text(message)
                .font(.system(size: 12.5))
                .foregroundStyle(state.bannerSuccess ? palette.success : palette.danger)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(state.bannerSuccess ? palette.successSoft : palette.dangerSoft)
        )
    }

    private var infoCard: some View {
        Card(palette: palette, padding: 16) {
            VStack(alignment: .leading, spacing: 0) {
                SectionLabel(palette: palette, text: "连接信息")
                    .padding(.bottom, 2)
                InfoRow(palette: palette, title: "认证服务器",
                        value: state.settings.portalBase
                            .replacingOccurrences(of: "http://", with: "")
                            .replacingOccurrences(of: "https://", with: ""),
                        mono: true)
                Hairline(palette: palette)
                InfoRow(palette: palette, title: "AC 名称",
                        value: state.settings.wlanAcName, mono: true)
                if !state.settings.displayUserIp.isEmpty {
                    Hairline(palette: palette)
                    InfoRow(palette: palette, title: "本机上网 IP",
                            value: state.settings.displayUserIp, mono: true)
                }
                if state.onlineStatus == .online, let live = state.liveDuration(at: now) {
                    Hairline(palette: palette)
                    InfoRow(palette: palette, title: "在线时长", value: live, mono: true)
                }
                Hairline(palette: palette)
                InfoRow(palette: palette, title: "设备类型",
                        value: state.settings.profile.label)
                if state.settings.profileId == "custom" {
                    Hairline(palette: palette)
                    InfoRow(palette: palette, title: "自定义 UA",
                            value: state.settings.customUa.isEmpty ? "未填写" : state.settings.customUa,
                            mono: true)
                }
            }
        }
    }

    private var recentCard: some View {
        Card(palette: palette, padding: 16) {
            VStack(alignment: .leading, spacing: 0) {
                HStack {
                    SectionLabel(palette: palette, text: "最近记录")
                        .padding(.bottom, 2)
                    Spacer()
                    if !state.logs.isEmpty {
                        Text("\(state.logs.count)")
                            .font(.system(size: 11, weight: .medium, design: .monospaced))
                            .foregroundStyle(palette.textFaint)
                            .padding(.trailing, 4)
                            .padding(.bottom, 6)
                    }
                }
                if state.logs.isEmpty {
                    Text("还没有认证记录")
                        .font(.system(size: 12.5))
                        .foregroundStyle(palette.textFaint)
                        .padding(.vertical, 14)
                } else {
                    ForEach(Array(state.logs.prefix(3).enumerated()), id: \.element.id) { index, entry in
                        if index > 0 { Hairline(palette: palette) }
                        LogRow(palette: palette, entry: entry, compact: true)
                    }
                }
            }
        }
    }
}

/// 单条记录：状态点 + 设备 + 相对时间 + 消息。
struct LogRow: View {
    let palette: Palette
    let entry: LogEntry
    var compact = false

    private var tone: Color { entry.success ? palette.success : palette.danger }

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Circle()
                .fill(tone)
                .frame(width: 7, height: 7)
                .padding(.top, 6)
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(entry.device.isEmpty ? "设备" : entry.device)
                        .font(.system(size: 12.5, weight: .medium))
                        .foregroundStyle(palette.text)
                    Text(entry.success ? "成功" : "失败")
                        .font(.system(size: 11, weight: .medium))
                        .foregroundStyle(tone)
                    Spacer(minLength: 4)
                    Text(Self.timeText(entry.date))
                        .font(.system(size: 11, design: .monospaced))
                        .foregroundStyle(palette.textFaint)
                }
                Text(entry.message)
                    .font(.system(size: 11.5))
                    .foregroundStyle(palette.textDim)
                    .lineLimit(compact ? 2 : nil)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.vertical, 9)
    }

    static func timeText(_ date: Date) -> String {
        let calendar = Calendar.current
        let formatter = DateFormatter()
        if calendar.isDateInToday(date) {
            formatter.dateFormat = "HH:mm:ss"
        } else if calendar.isDateInYesterday(date) {
            formatter.dateFormat = "'昨天' HH:mm"
        } else {
            formatter.dateFormat = "MM-dd HH:mm"
        }
        return formatter.string(from: date)
    }
}
