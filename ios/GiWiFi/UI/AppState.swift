import SwiftUI
import UIKit

/// 一次需要用户确认的操作。挂在状态上，由界面弹出系统弹窗，答案回传给挂起的认证任务。
struct ConfirmRequest: Identifiable {
    enum Kind { case rebind, switchDevice }

    let id = UUID()
    let kind: Kind
    let title: String
    let detail: String
    let acceptLabel: String
    let continuation: CheckedContinuation<Bool, Never>
}

/// 全局状态：设置、记录、认证进度与在线状态。
@MainActor
final class AppState: ObservableObject, ConfirmHandler {
    @Published var settings: Settings
    @Published var logs: [LogEntry]

    @Published private(set) var busy = false
    @Published private(set) var cancelling = false
    /// 正在注销当前在线设备（下线）。
    @Published private(set) var loggingOut = false
    @Published private(set) var stage: LoginStage = .preparing
    @Published private(set) var outcome: LoginOutcome?
    @Published private(set) var bannerMessage: String?
    @Published private(set) var bannerSuccess = false
    @Published private(set) var onlineStatus: OnlineStatus = .unknown
    @Published private(set) var onlineDuration: String?
    /// 最近一次从门户同步到在线时长的时刻，用于本地秒表推算当前时长。
    @Published private(set) var onlineDurationSyncedAt: Date?

    @Published var confirmRequest: ConfirmRequest?

    private let store = SettingsStore()
    private var authService: AuthService?
    private var task: Task<Void, Never>?
    private var didLoad = false

    init() {
        // 首屏直接同步读取：配置文件只有几 KB，避免页面先渲染默认值再闪一下。
        var loaded = store.load()
        if !loaded.remember { loaded.password = "" }
        settings = loaded
        logs = store.loadLogs()
    }

    // MARK: - 设置

    func update(_ transform: (inout Settings) -> Void) {
        var next = settings
        transform(&next)
        if next != settings {
            settings = next
            store.save(next)
        }
    }

    var userAgent: String { settings.userAgent }

    var canLogin: Bool {
        !busy && !loggingOut && !settings.username.trimmingCharacters(in: .whitespaces).isEmpty
    }

    var progressMessage: String? {
        guard busy else { return nil }
        return cancelling ? "正在停止认证…" : stage.label
    }

    // MARK: - 认证

    func login() {
        guard !busy, !loggingOut else { return }
        let s = settings
        if s.username.trimmingCharacters(in: .whitespaces).isEmpty {
            bannerSuccess = false
            bannerMessage = "请先在「设置」里填写校园网上网账号"
            return
        }
        let ua = s.userAgent
        guard !ua.trimmingCharacters(in: .whitespaces).isEmpty else {
            bannerSuccess = false
            bannerMessage = "自定义 UA 为空，请填写或换一个设备类型"
            return
        }

        busy = true
        cancelling = false
        stage = .preparing
        outcome = nil
        bannerMessage = nil
        bannerSuccess = false
        onlineStatus = .unknown

        let deviceLabel = s.profile.label
        task = Task { [weak self] in
            guard let self else { return }
            let service = AuthService(baseUrl: s.portalBase, wlanAcName: s.wlanAcName,
                                      wlanUserIp: s.wlanUserIp)
            self.authService = service

            var ok = false
            var text: String
            var duration: String?
            var result: LoginOutcome?
            var status: OnlineStatus = .unknown
            do {
                result = try await service.login(
                    username: s.username,
                    password: s.password,
                    userAgent: ua,
                    accountType: "2",
                    confirm: self,
                    onStage: { [weak self] stage in
                        Task { @MainActor in self?.stage = stage }
                    }
                )
                ok = result?.isSuccess ?? false
                text = result?.message ?? "未知结果"
                duration = result?.onlineDuration
                status = ok ? .online : .offline
            } catch is CancellationError {
                text = "认证已停止"
                status = .unknown
            } catch {
                text = PortalError.describe(error)
                status = .unknown
            }

            self.finishLogin(ok: ok, text: text, duration: duration,
                             status: status, outcome: result, device: deviceLabel)
        }
    }

    private func finishLogin(ok: Bool, text: String, duration: String?,
                             status: OnlineStatus, outcome: LoginOutcome?, device: String) {
        let entry = LogEntry(time: Date().timeIntervalSince1970 * 1000,
                             device: device, success: ok, message: text)
        logs.insert(entry, at: 0)
        if logs.count > 50 { logs.removeLast(logs.count - 50) }
        store.saveLogs(logs)

        busy = false
        cancelling = false
        authService = nil
        task = nil
        self.outcome = outcome
        bannerMessage = text
        bannerSuccess = ok
        onlineStatus = status
        if ok {
            onlineDuration = duration
            onlineDurationSyncedAt = duration == nil ? nil : Date()
        }
        if !ok && status != .online {
            onlineDuration = nil
            onlineDurationSyncedAt = nil
        }
        resolveConfirm(false)
    }

    func cancel() {
        guard busy else { return }
        cancelling = true
        authService?.cancel()
        task?.cancel()
    }

    /// 主动检测当前设备在线状态。
    func checkOnline() async {
        guard !busy, !loggingOut else { return }
        let s = settings
        let service = AuthService(baseUrl: s.portalBase, wlanAcName: s.wlanAcName,
                                  wlanUserIp: s.wlanUserIp)
        let status = await service.checkOnline(userAgent: s.userAgent)
        onlineStatus = status
        if status == .online {
            onlineDuration = await service.fetchOnlineDuration(userAgent: s.userAgent)
            onlineDurationSyncedAt = onlineDuration == nil ? nil : Date()
        } else {
            onlineDuration = nil
            onlineDurationSyncedAt = nil
        }
    }

    /// 以最近一次同步到的在线时长为基线，推算此刻应显示的 HH:MM:SS。
    func liveDuration(at date: Date) -> String? {
        guard let base = onlineDuration else { return nil }
        guard let synced = onlineDurationSyncedAt,
              let seconds = Self.parseDuration(base) else { return base }
        let delta = max(0, Int(date.timeIntervalSince(synced)))
        return Self.formatDuration(seconds + delta)
    }

    private static func parseDuration(_ text: String) -> Int? {
        let parts = text.split(separator: ":")
        guard parts.count == 3,
              let h = Int(parts[0]), let m = Int(parts[1]), let s = Int(parts[2]) else { return nil }
        return h * 3600 + m * 60 + s
    }

    private static func formatDuration(_ total: Int) -> String {
        let s = max(0, total)
        return String(format: "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    /// 主动注销当前在线设备。下线成功后本机立即断网，需要重新认证。
    func logout() async {
        guard !busy, !loggingOut else { return }
        let s = settings
        loggingOut = true
        bannerMessage = nil
        bannerSuccess = false
        let service = AuthService(baseUrl: s.portalBase, wlanAcName: s.wlanAcName,
                                  wlanUserIp: s.wlanUserIp)
        let ok = await service.logout(userAgent: s.userAgent)
        loggingOut = false
        let text = ok ? "已下线，本机已断开校园网认证会话" : "下线失败：门户未确认，请稍后重试"
        let entry = LogEntry(time: Date().timeIntervalSince1970 * 1000,
                             device: s.profile.label, success: ok, message: text)
        logs.insert(entry, at: 0)
        if logs.count > 50 { logs.removeLast(logs.count - 50) }
        store.saveLogs(logs)
        if ok {
            onlineStatus = .offline
            onlineDuration = nil
            onlineDurationSyncedAt = nil
        }
        bannerMessage = text
        bannerSuccess = ok
    }

    func clearLogs() {
        logs.removeAll()
        store.saveLogs(logs)
    }

    // MARK: - ConfirmHandler

    func confirmRebind(_ info: String) async -> Bool {
        await ask(kind: .rebind,
                  title: "门户要求更换绑定设备",
                  detail: info.isEmpty ? "该账号已绑定其他设备，是否更换为本机？" : info,
                  accept: "更换并继续")
    }

    func confirmSwitch() async -> Bool {
        await ask(kind: .switchDevice,
                  title: "当前设备已在线",
                  detail: "该设备已有一个在线会话，账号密码尚未验证。是否下线当前会话并重新认证？",
                  accept: "下线并切换")
    }

    private func ask(kind: ConfirmRequest.Kind, title: String,
                     detail: String, accept: String) async -> Bool {
        await withCheckedContinuation { continuation in
            confirmRequest = ConfirmRequest(kind: kind, title: title, detail: detail,
                                            acceptLabel: accept, continuation: continuation)
        }
    }

    func resolveConfirm(_ accepted: Bool) {
        guard let request = confirmRequest else { return }
        confirmRequest = nil
        request.continuation.resume(returning: accepted)
    }

    var darkMode: Bool {
        switch settings.themeMode {
        case .dark: return true
        case .light: return false
        case .system: return false
        }
    }

    func palette(systemDark: Bool) -> Palette {
        let dark = settings.themeMode == .system ? systemDark : settings.themeMode == .dark
        return Palette(dark: dark, accentKey: settings.accent, pureBlack: settings.pureBlack)
    }
}
