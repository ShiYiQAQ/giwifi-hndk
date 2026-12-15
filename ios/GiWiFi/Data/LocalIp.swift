import Darwin
import Foundation

/// 本机当前局域网 IPv4 探测（仅用于界面展示“本机上网 IP”）。
///
/// 认证请求不再携带 wlanuserip，由门户按请求来源 IP 识别，
/// 这样 iPhone / iPad 各自连校园网时都用自己的地址认证。
enum LocalIp {
    static func detect() -> String {
        var fallback = ""
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let first = ifaddr else { return "" }
        defer { freeifaddrs(ifaddr) }

        var ptr: UnsafeMutablePointer<ifaddrs>? = first
        while let p = ptr {
            defer { ptr = p.pointee.ifa_next }
            let flags = Int32(p.pointee.ifa_flags)
            guard (flags & IFF_UP) != 0, (flags & IFF_LOOPBACK) == 0 else { continue }
            guard let addr = p.pointee.ifa_addr,
                  addr.pointee.sa_family == UInt8(AF_INET) else { continue }

            let name = String(cString: p.pointee.ifa_name)
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            guard getnameinfo(addr, socklen_t(addr.pointee.sa_len),
                              &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 else { continue }
            let ip = String(cString: host)
            if ip.isEmpty || ip.hasPrefix("169.254.") { continue }
            if name == "en0" { return ip }
            if fallback.isEmpty { fallback = ip }
        }
        return fallback
    }
}
