import SwiftUI
import UIKit

/// 根容器：三个页面 + 自绘底部导航 + 全局确认弹窗。
struct RootView: View {
    @StateObject private var state = AppState()
    @Environment(\.colorScheme) private var systemScheme

    @State private var tab: Tab = .status

    enum Tab: Int, CaseIterable {
        case status, settings, logs

        var title: String {
            switch self {
            case .status: return "状态"
            case .settings: return "设置"
            case .logs: return "记录"
            }
        }

        var icon: String {
            switch self {
            case .status: return "dot.radiowaves.left.and.right"
            case .settings: return "slider.horizontal.3"
            case .logs: return "clock.arrow.circlepath"
            }
        }
    }

    private var palette: Palette {
        state.palette(systemDark: systemScheme == .dark)
    }

    /// 大屏（iPad 横屏）把内容收进居中的窄列，避免卡片被拉成一整屏那么宽；
    /// iPhone 上屏宽本来就小于这个值，等于不做任何限制。
    private var contentMaxWidth: CGFloat {
        UIDevice.current.userInterfaceIdiom == .pad ? 660 : 520
    }

    var body: some View {
        Group {
            switch tab {
            case .status:
                StatusView(state: state, palette: palette)
            case .settings:
                SettingsView(state: state, palette: palette)
            case .logs:
                LogsView(state: state, palette: palette)
            }
        }
        .frame(maxWidth: contentMaxWidth)
        .background(palette.bg)
        .safeAreaInset(edge: .bottom, spacing: 0) { bottomBar }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(palette.bg.ignoresSafeArea())
        .preferredColorScheme(preferredScheme)
        .animation(.easeInOut(duration: 0.22), value: tab)
        .task {
            // 冷启动先探一次在线状态，避免首屏一直显示“待检测”。
            await state.checkOnline()
        }
        .alert(item: $state.confirmRequest) { request in
            Alert(
                title: Text(request.title),
                message: Text(request.detail),
                primaryButton: .default(Text(request.acceptLabel)) {
                    state.resolveConfirm(true)
                },
                secondaryButton: .cancel(Text("取消")) {
                    state.resolveConfirm(false)
                }
            )
        }
    }

    private var preferredScheme: ColorScheme? {
        switch state.settings.themeMode {
        case .light: return .light
        case .dark: return .dark
        case .system: return nil
        }
    }

    private var tabItems: some View {
        HStack(spacing: 0) {
            ForEach(Tab.allCases, id: \.rawValue) { item in
                let active = tab == item
                Button {
                    tab = item
                } label: {
                    VStack(spacing: 4) {
                        Image(systemName: item.icon)
                            .font(.system(size: 16, weight: active ? .semibold : .regular))
                            .foregroundStyle(active ? palette.accent : palette.textFaint)
                        Text(item.title)
                            .font(.system(size: 10.5, weight: active ? .semibold : .regular))
                            .foregroundStyle(active ? palette.accent : palette.textFaint)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.top, 9)
                    .padding(.bottom, 6)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private var bottomBar: some View {
        #if compiler(>=6.2)
        // iOS 26 起系统提供液态玻璃材质；低版本和旧工具链回退到原来的实色底栏。
        if #available(iOS 26.0, *) {
            liquidGlassBar
        } else {
            legacyBar
        }
        #else
        legacyBar
        #endif
    }

    private var legacyBar: some View {
        tabItems
            .background(alignment: .top) {
                palette.navBg
                    .overlay(alignment: .top) {
                        Rectangle()
                            .fill(palette.stroke)
                            .frame(height: 0.5)
                    }
            }
    }

    #if compiler(>=6.2)
    /// 液态玻璃底栏：悬浮胶囊 + 系统玻璃材质（可交互，按压有折射高光）。
    @available(iOS 26.0, *)
    private var liquidGlassBar: some View {
        tabItems
            .padding(.horizontal, 4)
            .padding(.vertical, 1)
            .glassEffect(.regular.interactive(), in: Capsule())
            .padding(.horizontal, 14)
            .padding(.top, 2)
            .padding(.bottom, 4)
    }
    #endif
}
