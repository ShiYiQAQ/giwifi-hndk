import Foundation

/// 需要用户确认时回调。实现方在 MainActor 上弹窗，认证任务在此挂起等待答案，
/// 与门户页“点击确认才继续”的交互一致。
@MainActor
protocol ConfirmHandler: AnyObject {
    /// 用户在弹窗中确认换绑设备。
    func confirmRebind(_ info: String) async -> Bool
    /// 用户确认下线当前在线设备并切换。
    func confirmSwitch() async -> Bool
}

/// GiWiFi gportal 认证流程。
///
/// 完整流程（与门户页 JS 一致）：
/// 1. 以指定 UA 请求登录页，服务器据此渲染 device_type 等隐藏字段；
/// 2. 组装表单 → AES-128-CBC + ZeroPadding 加密；
/// 3. POST `/gportal/Web/loginAction`：
///    - `status=1`：认证成功，进一步查询在线时长；
///    - `resultCode=124`：服务器要求确认“更换绑定设备”，提交 resultData 后冷却 6 秒再认证；
///    - `resultCode=40`：跟随服务器要求跳转后重试；
///    - 其余错误码直接返回服务器提示。
final class AuthService {
    static let defaultBaseUrl = "http://172.19.1.11"
    static let defaultWlanAcName = "GiWiFi_HNDK"
    static let defaultWlanUserIp = "172.17.32.239"

    private let baseUrl: String
    private let wlanAcName: String
    private let wlanUserIp: String
    private let timeoutMs: Int
    /// 提交换绑后、再次认证前的冷却时间（门户页大约 6 秒后允许再次点击）。
    private let rebindCooldownMs: Int
    /// 门户登录接口自身的频率限制冷却（提示“请5秒后再试”）。
    private let portalCooldownMs: Int
    /// status=1 后轮询 logout 页确认上线的时间间隔。
    private let verifyIntervalMs: Int

    private var portal: PortalClient

    init(baseUrl: String, wlanAcName: String, wlanUserIp: String = "",
         timeoutMs: Int = 10_000, rebindCooldownMs: Int = 6_000,
         portalCooldownMs: Int = 6_000, verifyIntervalMs: Int = 2_000) {
        self.baseUrl = baseUrl
        self.wlanAcName = wlanAcName
        self.wlanUserIp = wlanUserIp.trimmingCharacters(in: .whitespaces)
        self.timeoutMs = timeoutMs
        self.rebindCooldownMs = rebindCooldownMs
        self.portalCooldownMs = portalCooldownMs
        self.verifyIntervalMs = verifyIntervalMs
        self.portal = PortalClient(baseUrl: baseUrl, wlanAcName: wlanAcName,
                                   wlanUserIp: wlanUserIp, timeoutMs: timeoutMs,
                                   verifyIntervalMs: verifyIntervalMs)
    }

    /// 中断当前认证流程。取消后 URLSession 的挂起请求立即失败。
    func cancel() {
        portal.close()
    }

    /// 每次认证都开新会话（清空旧 Cookie）。
    private func resetSession() {
        portal.close()
        portal = PortalClient(baseUrl: baseUrl, wlanAcName: wlanAcName,
                              wlanUserIp: wlanUserIp, timeoutMs: timeoutMs,
                              verifyIntervalMs: verifyIntervalMs)
    }

    // MARK: - 一键认证（含换绑 + 冷却 + 二次认证）

    func login(username: String, password: String, userAgent: String,
               accountType: String = "2",
               confirm: ConfirmHandler?,
               onStage: (@Sendable (LoginStage) -> Void)? = nil) async throws -> LoginOutcome {
        resetSession()
        let client = portal
        var rebindDone = false

        for _ in 1...6 {
            try Task.checkCancellation()
            onStage?(.submitting)

            let result = try await client.submitCredentials(username: username, password: password,
                                                            userAgent: userAgent,
                                                            accountType: accountType)
            switch result {
            case .alreadyOnline:
                // 已在线并不能证明账号密码正确。取消或注销失败都按“未完成认证”返回。
                let confirmed = await confirm?.confirmSwitch() ?? false
                guard confirmed else {
                    return .failed(message: "当前设备已在线，已取消切换（未验证账号密码）", resultCode: nil)
                }
                onStage?(.preparing)
                if await client.logout(userAgent: userAgent) == false {
                    return .failed(message: "注销失败，无法切换设备；请先在网页端手动下线后重试",
                                   resultCode: nil)
                }
                onStage?(.coolingDown)
                try await client.sleep(TimeInterval(portalCooldownMs) / 1000)
                continue

            case .success:
                // 只有 loginAction 返回 status=1 才算成功，且成功后还要复核设备是否真实上线，
                // 避免“密码错误也显示成功”的假成功。
                onStage?(.verifying)
                if try await client.verifyOnline(userAgent: userAgent) != .online {
                    return .failed(message: "服务器提示成功，但设备未检测到在线，请核对账号密码后重试",
                                   resultCode: nil)
                }
                let duration = try await client.fetchOnlineDuration(userAgent: userAgent)
                return .success(duration: duration)

            case .rebind(let info, let url):
                if rebindDone {
                    // 已换绑一次但服务器仍要求确认，可能绑定尚未生效，
                    // 不再重复消耗“更换设备次数”，等待后直接重试登录。
                    onStage?(.coolingDown)
                    try await client.sleep(8)
                    continue
                }
                onStage?(.rebinding)
                let confirmed = await confirm?.confirmRebind(info) ?? false
                guard confirmed else {
                    return .failed(message: "已取消换绑，认证未完成", resultCode: nil)
                }
                onStage?(.submitting)
                try await client.confirmRebind(url: url, userAgent: userAgent)
                rebindDone = true
                onStage?(.coolingDown)
                try await client.sleep(TimeInterval(rebindCooldownMs) / 1000)
                continue

            case .redirect(let url, _):
                if !url.isEmpty {
                    onStage?(.preparing)
                    _ = try? await client.getText(client.abs(url), userAgent: userAgent)
                    continue
                }
                return result

            case .failed(let message, _):
                if message.contains("频繁") || message.contains("稍后") {
                    onStage?(.coolingDown)
                    try await client.sleep(TimeInterval(portalCooldownMs) / 1000)
                    continue
                }
                return result
            }
        }
        return .failed(message: "多次尝试仍未成功，请稍后重试", resultCode: nil)
    }

    /// 当前设备在线状态。
    func checkOnline(userAgent: String) async -> OnlineStatus {
        await portal.checkOnline(userAgent: userAgent)
    }

    /// 当前设备在线时长（HH:MM:SS）；离线或解析失败返回 nil。
    func fetchOnlineDuration(userAgent: String) async -> String? {
        try? await portal.fetchOnlineDuration(userAgent: userAgent)
    }

    /// 注销当前在线设备；返回 true 表示门户确认下线（status=1）。
    func logout(userAgent: String) async -> Bool {
        await portal.logout(userAgent: userAgent)
    }
}
