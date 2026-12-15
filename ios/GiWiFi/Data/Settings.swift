import Foundation
import UIKit

/// 打开「设置」时即时生效的印象；所有值都持久化在 UserDefaults。
struct Settings: Equatable {
    /// 河南地矿职业学院门户（校本部）。不带 wlanuserip：由门户按请求来源 IP 识别，
    /// 否则手机会拿电脑的 IP 去认证，导致“服务器提示成功但未检测到在线”。
    static let defaultServer = "http://172.19.1.11/gportal/web/login?wlanacname=GiWiFi_HNDK"
    static let defaultWlanAc = "GiWiFi_HNDK"

    /// 仅用于升级迁移识别，不再作为默认值。
    static let legacyServers: Set<String> = [
        "http://100.100.9.2",
        "http://172.19.1.11/gportal/web/login?wlanacname=GiWiFi_HNDK&wlanuserip=172.17.32.239",
    ]
    static let legacyWlanAcs: Set<String> = ["GiWiFi_lnsfHG"]
    /// 旧版本全平台默认 "pc"；iOS 端按设备形态自动识别为 iPhone / iPad。
    static let legacyProfileId = "pc"

    /// 当前设备形态对应的默认设备预设。
    static var platformDefaultProfileId: String {
        UIDevice.current.userInterfaceIdiom == .pad ? "ipad" : "iphone"
    }

    enum Theme: String, CaseIterable {
        case system, light, dark
        var label: String {
            switch self {
            case .system: return "跟随系统"
            case .light: return "浅色"
            case .dark: return "深色"
            }
        }
    }

    var username = ""
    var password = ""
    var serverUrl = Settings.defaultServer
    var wlanAcName = Settings.defaultWlanAc
    var profileId = Settings.platformDefaultProfileId
    var customUa = ""
    var remember = true
    var themeMode: Theme = .system
    var accent = "blue"
    var pureBlack = false

    /// 门户地址可能被粘成完整登录页 URL（带路径与查询参数）。
    /// 会话层只需要协议 + 主机 + 端口，这里统一抽取。
    var portalBase: String {
        let raw = serverUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let components = URLComponents(string: raw.isEmpty ? Settings.defaultServer : raw),
              let host = components.host, !host.isEmpty else {
            return Settings.stripTrailingSlash(raw.isEmpty ? Settings.defaultServer : raw)
        }
        let scheme = (components.scheme?.isEmpty == false) ? components.scheme! : "http"
        let port = components.port.map { ":\($0)" } ?? ""
        return scheme + "://" + host + port
    }

    /// URL 里携带的 wlanuserip；没有则返回空串，由门户按真实 IP 处理。
    var wlanUserIp: String {
        guard let components = URLComponents(string: serverUrl.trimmingCharacters(in: .whitespacesAndNewlines)),
              let value = components.queryItems?.first(where: { $0.name == "wlanuserip" })?.value else {
            return ""
        }
        return value.trimmingCharacters(in: .whitespaces)
    }

    /// 界面展示用的本机上网 IP：优先 URL 显式指定，否则自动探测当前 Wi-Fi 地址。
    var displayUserIp: String {
        let explicit = wlanUserIp
        return explicit.isEmpty ? LocalIp.detect() : explicit
    }

    private static func stripTrailingSlash(_ value: String) -> String {
        var out = value
        while out.hasSuffix("/") { out.removeLast() }
        return out
    }

    var profile: DeviceProfile {
        if profileId == "custom" {
            return DeviceProfile(id: "custom", label: "自定义",
                                 userAgent: customUa.trimmingCharacters(in: .whitespacesAndNewlines))
        }
        return DeviceProfile.byId(profileId)
    }

    var userAgent: String { profile.userAgent }
}
