import SwiftUI
import UIKit

/// 设置页：账号、网络、设备类型、外观与关于。改动即时保存。
struct SettingsView: View {
    @ObservedObject var state: AppState
    let palette: Palette

    @State private var revealPassword = false
    @State private var showDevicePicker = false

    private func bind<T>(_ keyPath: WritableKeyPath<Settings, T>) -> Binding<T> {
        Binding(
            get: { state.settings[keyPath: keyPath] },
            set: { value in state.update { $0[keyPath: keyPath] = value } }
        )
    }

    private var version: String {
        let info = Bundle.main.infoDictionary
        let short = info?["CFBundleShortVersionString"] as? String ?? "1.0.0"
        let build = info?["CFBundleVersion"] as? String ?? "1"
        return "\(short) (\(build))"
    }

    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(alignment: .leading, spacing: 18) {
                VStack(alignment: .leading, spacing: 5) {
                    Text("设置")
                        .font(.system(size: 25, weight: .bold))
                        .foregroundStyle(palette.text)
                    Text("账号与门户参数只保存在本机")
                        .font(.system(size: 12.5))
                        .foregroundStyle(palette.textDim)
                }
                .padding(.horizontal, 20)
                .padding(.top, 8)

                section("账号") {
                    field(title: "手机号", text: bind(\.username),
                          placeholder: "请输入手机号", keyboard: .phonePad)
                    Hairline(palette: palette)
                    passwordField
                    Hairline(palette: palette)
                    toggleRow(title: "记住密码", subtitle: "关闭后不写入本机存储",
                              isOn: bind(\.remember))
                }

                section("门户") {
                    field(title: "认证服务器", text: bind(\.serverUrl),
                          placeholder: "http://172.19.1.11/gportal/web/login?...",
                          keyboard: .URL, mono: true)
                    Hairline(palette: palette)
                    field(title: "校园 AC 名称", text: bind(\.wlanAcName),
                          placeholder: "GiWiFi_HNDK", keyboard: .asciiCapable, mono: true)
                    Hairline(palette: palette)
                    deviceRow
                    if state.settings.profileId == "custom" {
                        Hairline(palette: palette)
                        field(title: "自定义 User-Agent", text: bind(\.customUa),
                              placeholder: "Mozilla/5.0 ...", keyboard: .asciiCapable, mono: true,
                              axis: .vertical)
                    }
                }

                section("外观") {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("主题")
                            .font(.system(size: 13))
                            .foregroundStyle(palette.textDim)
                        themeSegment
                    }
                    .padding(.vertical, 12)
                    Hairline(palette: palette)
                    VStack(alignment: .leading, spacing: 10) {
                        Text("主色")
                            .font(.system(size: 13))
                            .foregroundStyle(palette.textDim)
                        accentRow
                    }
                    .padding(.vertical, 12)
                    if state.settings.themeMode == .dark {
                        Hairline(palette: palette)
                        toggleRow(title: "纯黑背景", subtitle: "OLED 更省电、对比更强",
                                  isOn: bind(\.pureBlack))
                    }
                }

                section("关于") {
                    InfoRow(palette: palette, title: "版本", value: version, mono: true)
                    Hairline(palette: palette)
                    InfoRow(palette: palette, title: "协议", value: "gportal · AES-128-CBC", mono: true)
                    Hairline(palette: palette)
                    Button {
                        state.update { s in
                            s.serverUrl = Settings.defaultServer
                            s.wlanAcName = Settings.defaultWlanAc
                        }
                    } label: {
                        HStack {
                            Text("恢复默认门户参数")
                                .font(.system(size: 14))
                                .foregroundStyle(palette.accent)
                            Spacer()
                        }
                        .padding(.vertical, 12)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                }

                Text("可直接粘贴整条门户登录地址，程序会自动取出主机与 wlanuserip。\n认证失败常见原因：未连接校园 WiFi、账号欠费、密码错误、账号已绑定其他设备。")
                    .font(.system(size: 11.5))
                    .foregroundStyle(palette.textFaint)
                    .padding(.horizontal, 26)
                    .padding(.top, 2)
            }
            .padding(.bottom, 24)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(palette.bg)
        .sheet(isPresented: $showDevicePicker) {
            DevicePickerSheet(palette: palette,
                              selected: state.settings.profileId) { id in
                state.update { $0.profileId = id }
                showDevicePicker = false
            }
        }
    }

    // MARK: - 分区

    @ViewBuilder
    private func section<Content: View>(_ title: String,
                                        @ViewBuilder content: () -> Content) -> some View {
        let inner = content()
        return VStack(alignment: .leading, spacing: 0) {
            SectionLabel(palette: palette, text: title)
            Card(palette: palette, padding: 16) {
                VStack(alignment: .leading, spacing: 0) {
                    inner
                }
            }
        }
        .padding(.horizontal, 16)
    }

    private func field(title: String, text: Binding<String>, placeholder: String,
                       keyboard: UIKeyboardType, mono: Bool = false,
                       axis: Axis = .horizontal) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 12.5))
                .foregroundStyle(palette.textDim)
            TextField(placeholder, text: text, axis: axis)
                .font(mono ? .system(size: 13, design: .monospaced) : .system(size: 14))
                .foregroundStyle(palette.text)
                .keyboardType(keyboard)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .lineLimit(axis == .vertical ? 1...3 : 1...1)
                .padding(.horizontal, 12)
                .padding(.vertical, 11)
                .background(
                    RoundedRectangle(cornerRadius: 13, style: .continuous)
                        .fill(palette.cardAlt)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 13, style: .continuous)
                        .strokeBorder(palette.stroke, lineWidth: 1)
                )
        }
        .padding(.vertical, 12)
    }

    private var passwordField: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("密码")
                .font(.system(size: 12.5))
                .foregroundStyle(palette.textDim)
            HStack(spacing: 8) {
                Group {
                    if revealPassword {
                        TextField("上网密码", text: bind(\.password))
                    } else {
                        SecureField("上网密码", text: bind(\.password))
                    }
                }
                .font(.system(size: 14))
                .foregroundStyle(palette.text)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()

                Button {
                    revealPassword.toggle()
                } label: {
                    Image(systemName: revealPassword ? "eye.slash" : "eye")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.textFaint)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 11)
            .background(
                RoundedRectangle(cornerRadius: 13, style: .continuous)
                    .fill(palette.cardAlt)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 13, style: .continuous)
                    .strokeBorder(palette.stroke, lineWidth: 1)
            )
        }
        .padding(.vertical, 12)
    }

    private var deviceRow: some View {
        Button {
            showDevicePicker = true
        } label: {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("设备类型")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.textDim)
                    Text(state.settings.profile.label)
                        .font(.system(size: 14, weight: .medium))
                        .foregroundStyle(palette.text)
                }
                Spacer()
                Text("\(DeviceProfile.presets.count - 1) 种预设")
                    .font(.system(size: 11.5))
                    .foregroundStyle(palette.textFaint)
                Image(systemName: "chevron.right")
                    .font(.system(size: 11, weight: .semibold))
                    .foregroundStyle(palette.textFaint)
            }
            .padding(.vertical, 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private func toggleRow(title: String, subtitle: String, isOn: Binding<Bool>) -> some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 14))
                    .foregroundStyle(palette.text)
                Text(subtitle)
                    .font(.system(size: 11.5))
                    .foregroundStyle(palette.textFaint)
            }
            Spacer()
            Toggle("", isOn: isOn)
                .labelsHidden()
                .tint(palette.accent)
        }
        .padding(.vertical, 10)
    }

    private var themeSegment: some View {
        HStack(spacing: 4) {
            ForEach(Settings.Theme.allCases, id: \.self) { theme in
                let selected = state.settings.themeMode == theme
                Button {
                    state.update { $0.themeMode = theme }
                } label: {
                    Text(theme.label)
                        .font(.system(size: 12.5, weight: selected ? .semibold : .regular))
                        .foregroundStyle(selected ? palette.text : palette.textDim)
                        .frame(maxWidth: .infinity)
                        .frame(height: 36)
                        .background(
                            RoundedRectangle(cornerRadius: 11, style: .continuous)
                                .fill(selected ? palette.card : Color.clear)
                        )
                        .overlay(
                            RoundedRectangle(cornerRadius: 11, style: .continuous)
                                .strokeBorder(selected ? palette.stroke : .clear, lineWidth: 1)
                        )
                }
                .buttonStyle(.plain)
            }
        }
        .padding(4)
        .background(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .fill(palette.cardAlt)
        )
    }

    private var accentRow: some View {
        HStack(spacing: 12) {
            ForEach(Array(Palette.accentKeys.enumerated()), id: \.element) { index, key in
                let color = Palette.accentColor(key, dark: palette.dark)
                let selected = state.settings.accent == key
                Button {
                    state.update { $0.accent = key }
                } label: {
                    Circle()
                        .fill(color)
                        .frame(width: 30, height: 30)
                        .overlay(
                            Circle()
                                .strokeBorder(Color.white.opacity(selected ? 0.9 : 0),
                                              lineWidth: 2.5)
                        )
                        .overlay(
                            Circle()
                                .strokeBorder(selected ? color : .clear, lineWidth: 2)
                                .padding(-3.5)
                        )
                        .frame(maxWidth: .infinity)
                        .accessibilityLabel(Palette.accentLabels[index])
                }
                .buttonStyle(.plain)
            }
        }
    }
}

/// 设备类型选择：底部弹层，带说明文字。
struct DevicePickerSheet: View {
    let palette: Palette
    let selected: String
    let onSelect: (String) -> Void

    @Environment(\.dismiss) private var dismiss

    private let notes: [String: String] = [
        "pc": "伪装为桌面浏览器，占用电脑终端槽位",
        "android_phone": "伪装为安卓手机，占用手机终端槽位",
        "iphone": "伪装为 iPhone，占用手机终端槽位",
        "ipad": "伪装为 iPad，占用平板终端槽位",
        "custom": "自己填写 User-Agent，高级用法"
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 10) {
                    ForEach(DeviceProfile.presets) { profile in
                        let active = profile.id == selected
                        Button {
                            onSelect(profile.id)
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: icon(profile.id))
                                    .font(.system(size: 15, weight: .medium))
                                    .foregroundStyle(active ? palette.accent : palette.textDim)
                                    .frame(width: 34, height: 34)
                                    .background(
                                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                                            .fill(active ? palette.accentSofter : palette.cardAlt)
                                    )
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(profile.label)
                                        .font(.system(size: 14.5, weight: .medium))
                                        .foregroundStyle(palette.text)
                                    Text(notes[profile.id] ?? "")
                                        .font(.system(size: 11.5))
                                        .foregroundStyle(palette.textFaint)
                                }
                                Spacer()
                                if active {
                                    Image(systemName: "checkmark.circle.fill")
                                        .font(.system(size: 17))
                                        .foregroundStyle(palette.accent)
                                }
                            }
                            .padding(14)
                            .background(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .fill(palette.card)
                            )
                            .overlay(
                                RoundedRectangle(cornerRadius: 16, style: .continuous)
                                    .strokeBorder(active ? palette.accent.opacity(0.5) : palette.stroke,
                                                  lineWidth: 1)
                            )
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(16)
            }
            .background(palette.bg)
            .navigationTitle("设备类型")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("完成") { dismiss() }
                        .foregroundStyle(palette.accent)
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }

    private func icon(_ id: String) -> String {
        switch id {
        case "pc": return "desktopcomputer"
        case "android_phone": return "candybarphone"
        case "iphone": return "iphone"
        case "ipad": return "ipad"
        default: return "slider.horizontal.3"
        }
    }
}
