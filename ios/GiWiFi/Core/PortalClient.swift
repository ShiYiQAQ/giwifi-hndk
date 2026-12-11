import Foundation

/// GiWiFi gportal 的 HTTP 会话层。
///
/// 负责 Cookie 会话、跟随重定向、取消与异常归一化；认证流程（重试、换绑冷却、
/// 用户确认回调）留在 `AuthService`。整个会话复用同一个 Cookie 容器，与浏览器行为一致。
final class PortalClient {
    static let loginPath = "/gportal/web/login"
    static let logoutPath = "/gportal/web/logout"
    static let loginActionPath = "/gportal/Web/loginAction"
    static let logoutActionPath = "/gportal/Web/logoutAction"

    private static let maxRedirects = 5

    private let baseUrl: String
    private let wlanAcName: String
    private let wlanUserIp: String
    private let timeout: TimeInterval
    private let verifyInterval: TimeInterval

    /// 每个客户端独立的内存 Cookie 容器：新建实例即“清空 Cookie”，与浏览器开新会话等价。
    private let session: URLSession

    init(baseUrl: String, wlanAcName: String, wlanUserIp: String,
         timeoutMs: Int, verifyIntervalMs: Int) {
        var base = baseUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        while base.hasSuffix("/") { base.removeLast() }
        self.baseUrl = base
        self.wlanAcName = wlanAcName
        self.wlanUserIp = wlanUserIp.trimmingCharacters(in: .whitespaces)
        self.timeout = TimeInterval(timeoutMs) / 1000
        self.verifyInterval = TimeInterval(verifyIntervalMs) / 1000

        let config = URLSessionConfiguration.ephemeral
        config.timeoutIntervalForRequest = self.timeout
        config.timeoutIntervalForResource = self.timeout
        config.httpCookieAcceptPolicy = .always
        config.httpShouldSetCookies = true
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        config.urlCache = nil
        self.session = URLSession(configuration: config,
                                  delegate: RedirectBlocker(),
                                  delegateQueue: nil)
    }

    deinit {
        session.invalidateAndCancel()
    }

    func close() {
        session.invalidateAndCancel()
    }

    /// 相对路径 / 绝对 URL 统一解析。
    func abs(_ pathOrUrl: String) -> String {
        if pathOrUrl.hasPrefix("http://") || pathOrUrl.hasPrefix("https://") { return pathOrUrl }
        if let resolved = URL(string: pathOrUrl, relativeTo: URL(string: baseUrl + "/"))?.absoluteString {
            return resolved
        }
        return baseUrl + pathOrUrl
    }

    // MARK: - 页面与动作

    /// 拉取登录页 HTML。
    ///
    /// 门户对移动端 UA 返回的首页不含登录表单（页面 JS 会跳转到
    /// `?is_mobile=1&pagetype=login&logintype=1` 才渲染表单），这里按浏览器最终行为
    /// 依次尝试，只认带密码框的登录表单页。
    func fetchLoginPage(userAgent: String) async throws -> String {
        let ac = Form.encodeComponent(wlanAcName.trimmingCharacters(in: .whitespaces))
        // 校方给出的登录页地址带 wlanuserip，一并带上；为空时交给门户按真实 IP 处理。
        let ipPart = wlanUserIp.isEmpty ? "" : "&wlanuserip=" + Form.encodeComponent(wlanUserIp)
        let urls = [
            baseUrl + Self.loginPath + "?wlanacname=" + ac + ipPart,
            baseUrl + Self.loginPath + "?wlanacname=" + ac + ipPart
                + "&is_mobile=1&pagetype=login&logintype=1",
            baseUrl + Self.loginPath,
            baseUrl + Self.loginPath + "?is_mobile=1&pagetype=login&logintype=1",
            baseUrl + Self.loginPath + "?wlanuserip=10.0.0.1&wlanacname=GiWiFi"
        ]
        var lastError: Error?
        var firstPage: String?
        for url in urls {
            try Task.checkCancellation()
            do {
                let html = try await getText(url, userAgent: userAgent)
                if firstPage == nil { firstPage = html }
                if Self.hasPasswordInput(html) { return html }
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                lastError = error
            }
        }
        if let firstPage { return firstPage }
        if let lastError { throw lastError }
        throw PortalError.unreachable
    }

    /// 单次“拉登录页 → 加密 → 提交”并解析服务器返回。
    func submitCredentials(username: String, password: String,
                           userAgent: String, accountType: String) async throws -> LoginOutcome {
        let html = try await fetchLoginPage(userAgent: userAgent)

        guard Self.hasPasswordInput(html) else {
            // 移动端在线首页无表单，且页面 JS 模板里带“logout/online_duration”等字样，
            // 不能用文本提示判断在线，只能以 logout 页的 si 为准。
            if try await hasActiveSession(userAgent: userAgent) {
                return .alreadyOnline // 已在线不代表账号密码验证通过
            }
            return .failed(message: "响应不是登录页（可能已在线，或未连接校园网）", resultCode: nil)
        }

        // PC 端设备已在线时登录页仍渲染表单，不能仅凭表单判断状态。
        if try await hasActiveSession(userAgent: userAgent) {
            return .alreadyOnline
        }

        let hidden = Self.parseHiddenInputs(html)
        let iv = hidden["iv"] ?? ""
        let sign = hidden["sign"] ?? ""
        guard !iv.isEmpty else {
            return .failed(message: "登录页缺少 iv 参数，门户页面结构可能已变化", resultCode: nil)
        }
        guard !sign.isEmpty else {
            return .failed(message: "登录页缺少 sign 参数，门户页面结构可能已变化", resultCode: nil)
        }

        func val(_ key: String) -> String { hidden[key] ?? "" }
        func orDefault(_ value: String, _ fallback: String) -> String {
            value.isEmpty ? fallback : value
        }

        let fields: [String: String] = [
            "sign": sign,
            "sta_vlan": val("sta_vlan"),
            "sta_port": val("sta_port"),
            "sta_ip": val("sta_ip"),
            "nas_ip": val("nas_ip"),
            "nas_name": val("nas_name"),
            "last_url": val("last_url"),
            "request_ip": val("request_ip"),
            "device_mode": val("device_mode"),
            "device_type": orDefault(val("device_type"), "1"),
            "device_os_type": orDefault(val("device_os_type"), "3"),
            "is_mobile": orDefault(val("is_mobile"), "0"),
            "iv": iv,
            "login_type": orDefault(val("login_type"), "1"),
            "account_type": accountType,
            "user_account": username,
            "user_password": password
        ]

        let form = Form.build(fields)
        let data = try Aes.encryptZeroPadCBC(plaintext: form, key: Aes.key, iv: iv)

        let body = "data=" + Form.encodeComponent(data) + "&iv=" + Form.encodeComponent(iv)
        let response = try await postText(baseUrl + Self.loginActionPath,
                                          userAgent: userAgent, body: body,
                                          contentType: "application/x-www-form-urlencoded; charset=UTF-8")
        return Self.parseLoginResponse(response)
    }

    /// 解析 loginAction 的 JSON 响应。
    static func parseLoginResponse(_ body: String) -> LoginOutcome {
        let trimmed = body.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let data = trimmed.data(using: .utf8),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            let preview = String(trimmed.prefix(120))
            return .failed(message: "服务器响应解析失败：\(preview)", resultCode: nil)
        }

        let status = (json["status"] as? NSNumber)?.intValue ?? -1
        let info = json["info"] as? String ?? "未知响应"

        if status == 1 { return .success(duration: nil) }
        if status == 0 {
            if let detail = json["data"] as? [String: Any] {
                let code = (detail["resultCode"] as? NSNumber)?.stringValue
                    ?? (detail["resultCode"] as? String) ?? ""
                let resultData = detail["resultData"] as? String ?? ""
                switch code {
                case "124":
                    return .rebind(info: info, url: resultData)
                case "40":
                    return .redirect(url: resultData, message: info)
                case "114":
                    return .failed(message: "账号需要先设置密码，请到网页端操作：\(info)", resultCode: code)
                case "152":
                    return .failed(message: "账号需要修改密码，请到网页端操作：\(info)", resultCode: code)
                default:
                    return .failed(message: info, resultCode: code)
                }
            }
            return .failed(message: info, resultCode: nil)
        }
        return .failed(message: "未知响应：\(trimmed)", resultCode: nil)
    }

    /// 提交换绑确认（与门户页一致：POST 到 resultData，body 为空）。
    func confirmRebind(url: String, userAgent: String) async throws {
        guard !url.isEmpty else { throw PortalError.protocolChanged("换绑地址为空") }
        _ = try await postText(abs(url), userAgent: userAgent, body: "",
                              contentType: "application/x-www-form-urlencoded; charset=UTF-8")
    }

    /// 复核设备是否真实上线：请求 logout 页。带 si 隐藏域即在线；带密码框即离线。
    func verifyOnline(userAgent: String) async throws -> OnlineStatus {
        for attempt in 0..<6 {
            do {
                let html = try await getText(baseUrl + Self.logoutPath, userAgent: userAgent)
                if Self.hasPasswordInput(html) { return .offline }
                if Self.hasSiInput(html) { return .online }
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                // 单次失败继续轮询
            }
            if attempt < 5 {
                try await sleep(verifyInterval)
            }
        }
        return .unknown
    }

    /// 当前设备是否已有在线会话（门户只在下发 si 时表示在线）。
    func hasActiveSession(userAgent: String) async throws -> Bool {
        do {
            let html = try await getText(baseUrl + Self.logoutPath, userAgent: userAgent)
            return Self.hasSiInput(html)
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            return false
        }
    }

    /// 认证成功后查询在线时长（HH:MM:SS）；离线或解析失败返回 nil。
    func fetchOnlineDuration(userAgent: String) async throws -> String? {
        do {
            let html = try await getText(baseUrl + Self.logoutPath, userAgent: userAgent)
            if Self.hasPasswordInput(html) { return nil }
            guard let raw = Self.matchTimestamp(html), let start = TimeInterval(raw) else { return nil }
            let elapsed = Date().timeIntervalSince1970 - start
            guard elapsed >= 0 else { return nil }
            let seconds = Int(elapsed)
            return String(format: "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            return nil
        }
    }

    /// 当前设备在线状态。登录页在 PC 端无论在线与否都渲染表单，不能作为依据。
    func checkOnline(userAgent: String) async -> OnlineStatus {
        do {
            let html = try await getText(baseUrl + Self.logoutPath, userAgent: userAgent)
            if Self.hasSiInput(html) { return .online }
            if Self.hasPasswordInput(html) { return .offline }
            return .unknown
        } catch {
            return .unknown
        }
    }

    /// 注销当前在线设备（取 logout 页的 si 后 POST logoutAction）。
    func logout(userAgent: String) async -> Bool {
        do {
            let html = try await getText(baseUrl + Self.logoutPath, userAgent: userAgent)
            let si = Self.parseHiddenInputs(html)["si"] ?? ""
            guard !si.isEmpty else { return false }
            let body = "si=" + Form.encodeComponent(si)
            let response = try await postText(baseUrl + Self.logoutActionPath,
                                              userAgent: userAgent, body: body,
                                              contentType: "application/x-www-form-urlencoded; charset=UTF-8")
            let trimmed = response.trimmingCharacters(in: .whitespacesAndNewlines)
            guard let data = trimmed.data(using: .utf8),
                  let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
                return false
            }
            return (json["status"] as? NSNumber)?.intValue == 1
        } catch {
            return false
        }
    }

    // MARK: - HTTP 基础（会话复用 + 跟随重定向）

    func getText(_ url: String, userAgent: String) async throws -> String {
        try await execute(url, userAgent: userAgent, method: "GET", body: nil,
                          contentType: "application/x-www-form-urlencoded; charset=UTF-8")
    }

    func postText(_ url: String, userAgent: String, body: String,
                  contentType: String) async throws -> String {
        try await execute(url, userAgent: userAgent, method: "POST", body: body,
                          contentType: contentType)
    }

    private func execute(_ url: String, userAgent: String, method: String,
                         body: String?, contentType: String) async throws -> String {
        do {
            return try await executeRaw(url, userAgent: userAgent, method: method,
                                        body: body, contentType: contentType)
        } catch is CancellationError {
            throw CancellationError()
        } catch let error as PortalError {
            throw error
        } catch let error as URLError {
            if error.code == .cancelled { throw CancellationError() }
            if error.code == .timedOut { throw PortalError.timeout }
            throw PortalError.unreachable
        } catch {
            throw PortalError.unreachable
        }
    }

    private func executeRaw(_ url: String, userAgent: String, method: String,
                            body: String?, contentType: String) async throws -> String {
        var current = url
        var httpMethod = method
        var payload = body ?? ""

        for _ in 0...Self.maxRedirects {
            try Task.checkCancellation()

            guard let target = URL(string: current) else {
                throw PortalError.protocolChanged("URL 无法解析")
            }
            var request = URLRequest(url: target)
            request.httpMethod = httpMethod
            request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
            request.setValue("no-cache", forHTTPHeaderField: "Cache-Control")

            if httpMethod == "POST" {
                request.setValue(contentType, forHTTPHeaderField: "Content-Type")
                request.setValue("XMLHttpRequest", forHTTPHeaderField: "X-Requested-With")
                request.setValue("application/json, text/javascript, */*; q=0.01",
                                 forHTTPHeaderField: "Accept")
                request.httpBody = payload.data(using: .utf8)
            } else {
                request.setValue("text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                                 forHTTPHeaderField: "Accept")
            }

            let (data, response) = try await session.data(for: request)
            try Task.checkCancellation()

            guard let http = response as? HTTPURLResponse else {
                throw PortalError.protocolChanged("响应不是 HTTP 响应")
            }

            if (300..<400).contains(http.statusCode),
               let location = http.value(forHTTPHeaderField: "Location"),
               !location.isEmpty {
                current = URL(string: location, relativeTo: target)?.absoluteString ?? location
                // 浏览器语义：POST 收到 301/302/303 后改为 GET
                if http.statusCode == 301 || http.statusCode == 302 || http.statusCode == 303 {
                    httpMethod = "GET"
                    payload = ""
                }
                continue
            }

            if http.statusCode >= 400 {
                throw PortalError.httpStatus(http.statusCode)
            }

            return Self.decodeText(data)
        }
        throw PortalError.protocolChanged("重定向次数过多")
    }

    /// 门户页面以 UTF-8 为主，个别旧页面仍是 GB18030；解码失败时依次回落。
    private static func decodeText(_ data: Data) -> String {
        if let text = String(data: data, encoding: .utf8) { return text }
        let gb = CFStringConvertEncodingToNSStringEncoding(
            CFStringEncoding(CFStringEncodings.GB_18030_2000.rawValue))
        if let text = String(data: data, encoding: String.Encoding(rawValue: gb)) { return text }
        return String(decoding: data, as: UTF8.self)
    }

    // MARK: - HTML 解析

    private static let passwordInput = try! NSRegularExpression(
        pattern: "type\\s*=\\s*[\"']?password", options: [.caseInsensitive])
    private static let siInput = try! NSRegularExpression(
        pattern: "name\\s*=\\s*[\"']?si[\\s\"'>]", options: [.caseInsensitive])
    private static let inputTag = try! NSRegularExpression(
        pattern: "<input\\b[^>]*>", options: [.caseInsensitive])
    private static let timestampAttr = try! NSRegularExpression(
        pattern: "data-timestamp=[\"']?(\\d{10})")
    private static let startAttr = try! NSRegularExpression(
        pattern: "start\\s*=\\s*[\"']?(\\d{10})[\"']?")

    static func hasPasswordInput(_ html: String) -> Bool {
        firstMatch(passwordInput, html) != nil
    }

    static func hasSiInput(_ html: String) -> Bool {
        firstMatch(siInput, html) != nil
    }

    static func matchTimestamp(_ html: String) -> String? {
        if let m = firstMatch(timestampAttr, html) { return m }
        return firstMatch(startAttr, html)
    }

    private static func firstMatch(_ regex: NSRegularExpression, _ text: String) -> String? {
        let range = NSRange(text.startIndex..., in: text)
        guard let match = regex.firstMatch(in: text, options: [], range: range) else { return nil }
        if match.numberOfRanges > 1, let sub = Range(match.range(at: 1), in: text) {
            return String(text[sub])
        }
        return ""
    }

    /// 提取 `<input type="hidden">` 的 name/value。登录页只需要这一种字段。
    static func parseHiddenInputs(_ html: String) -> [String: String] {
        var result: [String: String] = [:]
        let range = NSRange(html.startIndex..., in: html)
        for match in inputTag.matches(in: html, options: [], range: range) {
            guard let tagRange = Range(match.range, in: html) else { continue }
            let tag = String(html[tagRange])
            guard let type = readAttr(tag, "type"), type.lowercased() == "hidden" else { continue }
            guard let name = readAttr(tag, "name"), !name.isEmpty else { continue }
            result[name] = readAttr(tag, "value") ?? ""
        }
        return result
    }

    private static func readAttr(_ tag: String, _ name: String) -> String? {
        let pattern = name + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))"
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else {
            return nil
        }
        let range = NSRange(tag.startIndex..., in: tag)
        guard let match = regex.firstMatch(in: tag, options: [], range: range) else { return nil }
        for index in 1..<match.numberOfRanges {
            if let sub = Range(match.range(at: index), in: tag) {
                return String(tag[sub])
            }
        }
        return nil
    }

    /// 可被取消的等待。
    func sleep(_ seconds: TimeInterval) async throws {
        let end = Date().addingTimeInterval(seconds)
        while Date() < end {
            try Task.checkCancellation()
            let slice = min(0.2, max(0.01, end.timeIntervalSinceNow))
            try await Task.sleep(nanoseconds: UInt64(slice * 1_000_000_000))
        }
        try Task.checkCancellation()
    }
}

/// 阻止 URLSession 自动跟随重定向：由 `executeRaw` 按浏览器语义逐跳处理，
/// 否则 302 会吃掉 Cookie 与后续请求体。
private final class RedirectBlocker: NSObject, URLSessionTaskDelegate {
    func urlSession(_ session: URLSession, task: URLSessionTask,
                    willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest,
                    completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}
