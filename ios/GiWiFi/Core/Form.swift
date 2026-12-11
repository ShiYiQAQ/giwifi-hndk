import Foundation

/// 与门户页登录表单一致的字段顺序与百分号编码。
///
/// 编码规则对齐浏览器 / Python `quote(s, safe='')`：仅保留 `A-Za-z0-9-._~`，
/// 其余按 UTF-8 字节百分号编码。
enum Form {
    /// 门户 aes.js 提交时按此顺序拼接 key=value&...
    static let fieldOrder = [
        "sign", "sta_vlan", "sta_port", "sta_ip", "nas_ip", "nas_name",
        "last_url", "request_ip", "device_mode", "device_type", "device_os_type",
        "is_mobile", "iv", "login_type", "account_type", "user_account", "user_password"
    ]

    private static let unreserved: Set<UInt8> = {
        var set = Set<UInt8>()
        for c in UInt8(ascii: "a")...UInt8(ascii: "z") { set.insert(c) }
        for c in UInt8(ascii: "A")...UInt8(ascii: "Z") { set.insert(c) }
        for c in UInt8(ascii: "0")...UInt8(ascii: "9") { set.insert(c) }
        for c in [UInt8(ascii: "-"), UInt8(ascii: "_"), UInt8(ascii: "."), UInt8(ascii: "~")] {
            set.insert(c)
        }
        return set
    }()

    static func encodeComponent(_ value: String) -> String {
        var out = ""
        out.reserveCapacity(value.utf8.count + 16)
        for byte in value.utf8 {
            if unreserved.contains(byte) {
                out.append(Character(UnicodeScalar(byte)))
            } else {
                out += String(format: "%%%02X", byte)
            }
        }
        return out
    }

    static func build(_ fields: [String: String]) -> String {
        fieldOrder.map { key in
            encodeComponent(key) + "=" + encodeComponent(fields[key] ?? "")
        }.joined(separator: "&")
    }
}
