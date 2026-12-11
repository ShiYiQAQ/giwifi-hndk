import Foundation

/// 认证流程中的错误。文案面向用户，不暴露底层异常细节。
enum PortalError: LocalizedError, Equatable {
    case unreachable
    case timeout
    case httpStatus(Int)
    case protocolChanged(String)

    var errorDescription: String? {
        switch self {
        case .unreachable:
            return "无法连接校园网门户，请先连接校园 WiFi 后重试"
        case .timeout:
            return "连接门户超时，请检查网络后重试"
        case .httpStatus(let code):
            return "门户返回异常状态 \(code)"
        case .protocolChanged(let detail):
            return "门户页面结构可能已变化：\(detail)"
        }
    }

    static func describe(_ error: Error) -> String {
        if let portal = error as? PortalError { return portal.errorDescription ?? "未知错误" }
        if error is CancellationError { return "认证已停止" }
        let ns = error as NSError
        switch ns.code {
        case NSURLErrorTimedOut: return PortalError.timeout.errorDescription!
        case NSURLErrorCannotConnectToHost, NSURLErrorCannotFindHost,
             NSURLErrorNetworkConnectionLost, NSURLErrorNotConnectedToInternet:
            return PortalError.unreachable.errorDescription!
        default:
            return ns.localizedDescription
        }
    }
}
