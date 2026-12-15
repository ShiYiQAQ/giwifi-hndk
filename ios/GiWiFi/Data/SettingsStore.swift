import Foundation

/// 设置与记录的本地存储。读取失败一律回落默认值，不把异常抛给界面。
struct SettingsStore {
    private let defaults = UserDefaults.standard

    private enum Key {
        static let username = "username"
        static let password = "password"
        static let server = "server_url"
        static let wlanAc = "wlan_ac_name"
        static let profile = "profile_id"
        static let customUa = "custom_ua"
        static let remember = "remember"
        static let theme = "theme_mode"
        static let accent = "accent"
        static let pureBlack = "pure_black"
        static let logs = "auth_logs"
    }

    func load() -> Settings {
        var s = Settings()
        s.username = defaults.string(forKey: Key.username) ?? ""
        s.password = defaults.string(forKey: Key.password) ?? ""
        s.serverUrl = defaults.string(forKey: Key.server) ?? Settings.defaultServer
        s.wlanAcName = defaults.string(forKey: Key.wlanAc) ?? Settings.defaultWlanAc
        let storedProfile = defaults.string(forKey: Key.profile)?.trimmingCharacters(in: .whitespaces) ?? ""
        // 旧版本全平台默认 "pc"：iOS 端按当前设备自动识别为 iPhone / iPad。
        if storedProfile.isEmpty || storedProfile == Settings.legacyProfileId {
            s.profileId = Settings.platformDefaultProfileId
        } else {
            s.profileId = storedProfile
        }
        s.customUa = defaults.string(forKey: Key.customUa) ?? ""
        s.remember = defaults.object(forKey: Key.remember) as? Bool ?? true
        s.themeMode = Settings.Theme(rawValue: defaults.string(forKey: Key.theme) ?? "system") ?? .system
        s.accent = defaults.string(forKey: Key.accent) ?? "blue"
        s.pureBlack = defaults.object(forKey: Key.pureBlack) as? Bool ?? false
        // 旧默认值指向另一所学校：升级时迁移，用户自填的地址保持不变。
        if s.serverUrl.isEmpty || Settings.legacyServers.contains(s.serverUrl) {
            s.serverUrl = Settings.defaultServer
        }
        if s.wlanAcName.isEmpty || Settings.legacyWlanAcs.contains(s.wlanAcName) {
            s.wlanAcName = Settings.defaultWlanAc
        }
        return s
    }

    func save(_ s: Settings) {
        defaults.set(s.username, forKey: Key.username)
        // 不记住密码时不留明文：写入空串而不是删除键，避免下次读到 nil 又被当成“未设置”。
        defaults.set(s.remember ? s.password : "", forKey: Key.password)
        defaults.set(s.serverUrl, forKey: Key.server)
        defaults.set(s.wlanAcName, forKey: Key.wlanAc)
        defaults.set(s.profileId, forKey: Key.profile)
        defaults.set(s.customUa, forKey: Key.customUa)
        defaults.set(s.remember, forKey: Key.remember)
        defaults.set(s.themeMode.rawValue, forKey: Key.theme)
        defaults.set(s.accent, forKey: Key.accent)
        defaults.set(s.pureBlack, forKey: Key.pureBlack)
    }

    func loadLogs() -> [LogEntry] {
        guard let data = defaults.data(forKey: Key.logs) else { return [] }
        return (try? JSONDecoder().decode([LogEntry].self, from: data)) ?? []
    }

    func saveLogs(_ entries: [LogEntry]) {
        guard let data = try? JSONEncoder().encode(entries) else { return }
        defaults.set(data, forKey: Key.logs)
    }
}
