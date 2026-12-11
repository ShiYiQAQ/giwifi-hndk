import Foundation

/// 一次认证尝试的结局。五个分支互斥。
enum LoginOutcome {
    case success(duration: String?)
    case rebind(info: String, url: String)
    case redirect(url: String, message: String)
    case alreadyOnline
    case failed(message: String, resultCode: String?)

    var isSuccess: Bool {
        if case .success = self { return true }
        return false
    }

    var message: String {
        switch self {
        case .success(let duration):
            guard let duration else { return "认证成功" }
            return "认证成功，当前在线时长 \(duration)"
        case .rebind(let info, _):
            return info
        case .redirect(_, let message):
            return message
        case .alreadyOnline:
            return "当前设备已在线"
        case .failed(let message, _):
            return message
        }
    }

    var onlineDuration: String? {
        if case .success(let duration) = self { return duration }
        return nil
    }
}

/// 认证进行中的阶段，用于界面进度文案。
enum LoginStage: Equatable {
    case preparing, submitting, rebinding, coolingDown, verifying

    var label: String {
        switch self {
        case .preparing: return "正在准备认证…"
        case .submitting: return "正在提交认证…"
        case .rebinding: return "正在更换绑定设备…"
        case .coolingDown: return "等待门户冷却…"
        case .verifying: return "正在校验在线状态…"
        }
    }
}

/// 当前设备在线状态。
enum OnlineStatus: Equatable {
    case online, offline, unknown
}
