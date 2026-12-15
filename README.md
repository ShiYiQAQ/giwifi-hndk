# GiWiFi 校园网一键认证（Android / iOS / Windows）

[![Build iOS IPA](https://github.com/ShiYiQAQ/giwifi-hndk/actions/workflows/ios-ipa.yml/badge.svg?branch=main)](https://github.com/ShiYiQAQ/giwifi-hndk/actions/workflows/ios-ipa.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

把原 Flutter 版 GiWiFi 认证客户端重写为三端原生实现：**Android（Java + Material 3）**、**iOS（SwiftUI，iOS 17+）**、**Windows（Electron 33）**。三端使用同一套认证协议逻辑，界面各自按平台习惯重做，手机 / 平板 / 桌面窗口均做了宽度适配。

默认配置面向 **河南地矿职业学院（校本部）**，其他使用相同 GiWiFi `gportal` 门户的学校也可以在「设置」里改门户地址与 AC 名称后使用。

> ⚠️ 非学校官方软件。请仅用于你本人已获授权的校园网账号。上网账号通常是**手机号**，密码为校园网密码。

## 特性

**认证流程（与门户网页 JS 一致）**

- 拉取登录页 → 收集隐藏域 → 组装表单 → **AES-128-CBC + ZeroPadding** 加密 → `POST /gportal/Web/loginAction`
- `status=1` 后仍轮询 logout 页复核设备是否真实上线，避免“密码错误也显示成功”
- `resultCode=124`：弹出确认，提交 `resultData` 换绑设备 → 冷却 6 秒 → 自动再次认证
- `resultCode=40`：跟随服务器要求跳转后重试
- 已在线：不把“已在线”当作密码正确，询问后下线切换，冷却后重新认证
- 频率限制（“请 5 秒后再试” / “频繁”）：自动冷却重试，最多 6 轮
- 认证全程可中断（断开连接即取消）

**设备与网络**

- **自动识别设备类型**：安卓手机 → `安卓手机`、安卓平板（最小宽度 ≥ 600dp）→ `安卓平板`、iPhone → `iPhone`、iPad → `iPad`、桌面端 → `电脑`；也可在设置里手动切换预设或填自定义 User-Agent
- 门户地址支持**整条粘贴**：自动截出 `协议 + 主机 + 端口`，并解析 `wlanacname`、`wlanuserip`（若显式填写）
- 默认不再携带 `wlanuserip`，由门户按**请求来源 IP** 识别——手机、平板、电脑各自连校园网都能拿到自己的地址；旧版本的默认地址会自动迁移
- 「本机上网 IP」自动探测当前局域网 IPv4（仅用于展示）
- 在线状态检测、在线时长 `HH:MM:SS`（每秒实时跳动）
- **下线按钮**：已在线时出现，二次确认后注销当前在线会话（下线后立即断网，属预期行为）

**界面**

- 状态 / 设置 / 记录三页；状态圆环（在线满环渐变 + 呼吸光晕，认证中转动弧）
- 主题：跟随系统 / 浅色 / 深色，5 套主色，深色下可选纯黑
- 认证记录最近 50 条，可复制、可清空
- 手机满宽；平板 / 大屏居中收敛（Android 640dp、iOS 660pt）
- **iOS 26+ 底部标签栏使用液态玻璃（Liquid Glass）悬浮胶囊**，低版本回退为实色底栏
- Windows 桌面端支持**开机自启动**与便携单文件运行；iPhone 竖屏、iPad 四向

**隐私**

- 账号密码只保存在本机；认证请求直接发往你填写的门户，不经过任何第三方服务器
- 本机无 Mac 的免费 Apple ID 签名场景才需要第三方 anisette 服务，且只发送 anisette 数据，不会经过 Apple ID 密码

## 截图

Android：

| 状态（已在线 + 下线按钮） | 设置 |
| --- | --- |
| <img src="docs/screenshots/android-status.png" width="300" /> | <img src="docs/screenshots/android-settings.png" width="300" /> |

Windows 桌面：

| 状态 | 设置 |
| --- | --- |
| <img src="docs/screenshots/desktop-status.png" width="460" /> | <img src="docs/screenshots/desktop-settings.png" width="460" /> |

| 深色 | 记录 |
| --- | --- |
| <img src="docs/screenshots/desktop-dark.png" width="460" /> | <img src="docs/screenshots/desktop-logs.png" width="460" /> |

平板布局与错误提示：`docs/screenshots/tablet.png`、`docs/screenshots/error-banner.png`

## 快速开始

### Android

1. 前往 [Releases](../../releases/latest) 下载 `GiWiFi-*-hndk.apk` 安装（或自行编译）
2. 连上校园 Wi-Fi，打开应用 →「设置」填手机号和密码 →「状态」点「一键认证」
3. 在线后圆环显示「已在线」与实时在线时长，下方出现「下线」按钮

### Windows

1. 前往 [Releases](../../releases/latest) 下载 `GiWiFi-*-win-x64.exe`，双击即用（便携单文件，首次启动自解压到临时目录）
2. 首次打开填写手机号与密码，点「一键认证」
3. 「设置」里可开启**开机自启动**（写入 `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`）
4. 配置与记录保存在 `%APPDATA%\giwifi-desktop\settings.json`、`logs.json`

### iOS

iOS 应用必须使用**你自己的 Apple ID** 签名后安装，仓库不提供已签名 IPA。Releases 中附带的是未签名包 `GiWiFi-unsigned.ipa`，或从 Actions 最新一次成功构建的 artifact 下载。

在 Windows 上给未签名 IPA 签名并安装，可用 [Apparition](https://apparition.illixion.com/)：

1. 安装 Apparition 桌面端；iPhone 用数据线连电脑、解锁并「信任此电脑」
2. **免费 Apple ID 签名需要 anisette 来源**（苹果自 2026-10-22 起拒绝伪造身份；爱思助手等老工具会报 `-80046`）。Windows 上在 Apparition 设置里选第三方服务器，例如 `https://mac-ani.jkcoxson.com`（只发送 anisette 数据，不会经过 Apple ID 密码）
3. 登录 Apple ID 后，按 Apparition 的 Install 流程选择下载好的 IPA 安装
4. 首次打开如需：设置 → 通用 → **VPN 与设备管理** → 信任你的 Apple ID；iOS 16+ 需在 设置 → 隐私与安全性 → **开发者模式** 打开并重启
5. 免费 Apple ID 限制：同时最多 3 个自签应用、7 天后需重签（可用 Apparition 每日自动续签 / 快捷指令）

装好后：手机连校园网 → 打开 GiWiFi → 设置里确认账号 → 状态页「一键认证」。iOS 26 及以上系统的底栏会自动使用液态玻璃效果。

> Apparition 报 `RemotePairing connection deadline has elapsed` 通常是配对记录里的旧 IP 过期，换网络后会触发；重新 USB 配对即可：`apparition-cli pair --usb <UDID>`。

## 默认配置与自定义

| 项 | 默认值 |
| --- | --- |
| 门户地址 | `http://172.19.1.11/gportal/web/login?wlanacname=GiWiFi_HNDK` |
| AC 名称（`wlanacname`） | `GiWiFi_HNDK` |
| `wlanuserip` | 留空（由门户按请求来源 IP 自动识别；显式填写在 URL 中仍生效） |
| 账号类型（`account_type`） | `2`（手机号账号） |
| 兼容迁移 | 旧默认地址 `…&wlanuserip=172.17.32.239` 与更早的 `http://100.100.9.2` 会自动迁移为新默认 |

**换一所学校**：在「设置 → 认证网络」里把门户地址粘贴成该校浏览器地址栏里的完整登录页地址、填好 AC 名称即可；若该校账号类型不是手机号（`account_type=2`），需修改：

- Android：`android/app/src/main/java/com/lnnu/giwifi/AppState.java` 中 `service.login(..., "2", ...)`
- iOS：`ios/GiWiFi/UI/AppState.swift` 中 `accountType: "2"`
- 桌面：`desktop/src/main/main.js` 中 `service.login(..., '2', ...)`

设备类型默认值：Android 工程 `Settings.DEFAULT_PROFILE_ID = "android_phone"`（平板自动选 `android_pad`）、iOS 按 `UIDevice.idiom` 选 `iphone` / `ipad`、桌面固定 `pc`。

## 认证协议说明

三端各自独立实现，行为一致：

1. `GET /gportal/web/login?wlanacname=<AC>`（可用 UA 决定门户渲染 `device_type` / `device_os_type` / `is_mobile` 等隐藏字段；`wlanuserip` 缺省时门户以请求来源 IP 作为 `sta_ip`）
2. 解析页面隐藏域（`sign`、`iv`、`sta_ip`、`nas_name`、`device_type` 等）
3. 表单 URL 编码 → AES-128-CBC / ZeroPadding（key 由页面 `sign` 派生）→ `POST /gportal/Web/loginAction`
4. 根据响应 JSON 的 `status` / `resultCode` 等分支处理：成功（`status=1`）、换绑（`124`）、跳转（`40`）、限频冷却等
5. 成功后请求 `GET /gportal/web/logout`：带 `si` 隐藏域即在线；轮询直到确认上线，并从页面时间戳计算在线时长
6. 注销：取 logout 页 `si` → `POST /gportal/Web/logoutAction`（`status=1` 视为成功）

> 门户为明文 HTTP，iOS `Info.plist` 已开启 ATS 例外（`NSAllowsArbitraryLoads` / `NSAllowsLocalNetworking`）；Android 与桌面端同样按门户实际协议使用 HTTP。

## 目录结构

```
android/                          Android 原生工程（Gradle 8.7 + AGP 8.5.2，minSdk 24 / target 34）
  app/src/main/java/com/lnnu/giwifi/
    net/                          Aes, Form, PortalClient, AuthService, LoginOutcome, CancelToken, LoginStage
    data/                         Settings(URL 解析/迁移), SettingsStore, DeviceProfile, LocalIp, LogEntry
    ui/                           Palette, Ui, Glyph, RingView, StatusPage, SettingsPage, LogsPage, BottomBar
    AppState.java                 全局状态与认证/下线/检测编排
    MainActivity.java             单 Activity + 三页 + 平板宽度收敛 + 确认弹窗
ios/                              iOS SwiftUI 工程（iOS 17+，Bundle ID com.hndk.giwifi）
  GiWiFi.xcodeproj                Xcode 工程（由 tools/gen_xcodeproj.py 生成，新增 Swift 文件后需重生成）
  GiWiFi/
    Core/                         Aes, Form, PortalClient, AuthService, LoginOutcome, PortalError
    Data/                         Settings, SettingsStore, DeviceProfile, LocalIp, LogEntry
    UI/                           Palette, AppState, Components, StatusRing, StatusView, SettingsView, LogsView, RootView
desktop/                          Windows 桌面工程（Electron 33 + electron-builder，便携单文件）
  src/main/                       net/(aes, form, portal, auth), store, main, preload
  src/renderer/                   index.html, style.css, app.js
.github/workflows/ios-ipa.yml     GitHub Actions：macOS 26 + Xcode 26 归档并打包未签名 IPA
tools/                            图标与 Xcode 工程生成、CI 触发/监控、API 推送脚本（纯 Python / Node）
docs/screenshots/                 实机截图
```

## 构建

### Android

环境：JDK 17、Android SDK（platform 34、build-tools 34.0.0）。

```bash
cd android
./gradlew assembleDebug            # 调试包，无需签名配置
./gradlew assembleRelease          # 正式包（约 1.4 MB，R8 + 资源压缩）
```

Release 签名从 `android/keystore.properties` 读取（**不进版本库**，请自备密钥）：

```properties
storeFile=你的.jks
storePassword=...
keyAlias=...
keyPassword=...
```

没有该文件时 release 包不会签名，可自行用 `apksigner` 处理。产物位于 `android/app/build/outputs/apk/release/`。

### iOS

环境：macOS + Xcode 15 及以上（**Xcode 26 / iOS 26 SDK 才能编进液态玻璃分支**；旧工具链会自动跳过该分支并回退实色底栏）。

- 直接打开 `ios/GiWiFi.xcodeproj`，在 *Signing & Capabilities* 选择自己的 Team 后运行；
- 部署目标 iOS 17.0，arm64，iPhone 竖屏 + iPad 四向；Bundle ID 默认 `com.hndk.giwifi`，自行签名时可改；
- 新增或删除 Swift 文件后运行 `python tools/gen_xcodeproj.py` 重新生成工程（文件清单写在脚本的 `SOURCES` 里）；
- 网络层使用 `URLSession` + 禁止自动重定向的 delegate，按浏览器语义逐跳跟随并手工维护 Cookie。

#### 没有 Mac 时用 GitHub Actions 出未签名 IPA

仓库内置 `.github/workflows/ios-ipa.yml`：

- 触发方式：Actions 页面 → `Build iOS IPA` → **Run workflow**（可勾选 `clean_build`）；或推送 `v*` tag 自动发 Release
- Runner：`macos-26`（Xcode 26，默认即可选到最高版本 Xcode）；`CODE_SIGNING_ALLOWED=NO` 跳过签名，**不需要 Apple 开发者账号**
- 构建号：`CURRENT_PROJECT_VERSION = github.run_number`，每次自增
- 产物：Artifacts 里的 `GiWiFi-unsigned-ipa`；构建失败时上传 `xcode-build-logs`
- 也可本地脚本一键触发/下载（需 `repo` + `workflow` 权限的 GitHub Token，仅通过环境变量传入，不落盘）：

```bash
GITHUB_TOKEN=ghp_xxx bash tools/rebuild_ipa.sh
```

> Fork 后请先把 `tools/rebuild_ipa.sh`、`tools/watch_run.py`、`tools/push_via_api.py` 顶部的 `OWNER` / `REPO` 改成你自己的仓库，或直接用 Actions 网页操作。

### Windows 桌面

环境：Node.js 18+（无需 Java / Android SDK）。

```bash
cd desktop
npm install                        # 国内可加 ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/
npm start                          # 开发运行
npm run dist                       # 打包 dist/GiWiFi-1.0.0-win-x64.exe（便携单文件）
```

- 打包配置使用 `"signAndEditExecutable": false` 规避 Windows 上 `winCodeSign` 符号链接解压失败的问题；
- 便携版不写注册表、不装服务，配置位于 `%APPDATA%\giwifi-desktop\`；
- 开机自启动由应用内开关写入当前用户 `Run` 键（`com.lnnu.giwifi.desktop`）。

## 自定义与二次开发提示

- **添加设备预设**：Android 改 `DeviceProfile.java` 的 `PRESETS`，iOS 改 `DeviceProfile.swift` 的 `presets`，桌面改 `store.js` 的 `PROFILES`
- **图标**：`tools/gen_icons.py`、`tools/gen_ios_icon.py` 为纯 Python 栅格化脚本，无第三方依赖
- **配色 / 主题**：三端 `Palette` 定义一致，5 套主色见 `store.js` 的 `ACCENT_KEYS` 与各端 `Palette`
- **新增页面**：Android 继承 `ui/Page.java` 并在 `MainActivity` 注册；iOS 在 `RootView` 增加 `Tab` 分支

## 已知限制

- 免费 Apple ID 自签应用 7 天过期，同时最多 3 个；需重新签名
- 认证期间任何时候**注销/下线**都会立即断开外网（门户在内网仍可访问），这是校园网门户本身的行为
- 不同学校门户可能有额外参数或不同 `account_type`，默认配置只保证河南地矿职业学院门户
- Windows 端未签名 exe 首次运行可能触发 SmartScreen 提示
- 记住账号时密码以明文存放在本机配置中（与上游实现一致），公共电脑请关闭「记住账号」

## 致谢与许可

本项目基于以下上游项目的认证协议实现进行**原生重写**：

- [Yanmo552/giwifi-ua-switcher](https://github.com/Yanmo552/giwifi-ua-switcher) — 原 Flutter 认证流程与 UI/协议实现
- `giwifi-master`（Flutter 适配版，作者 Yanmo552、Eternite-0）— 门户会话复核、换绑等流程参考

上游项目采用 **MIT License**，本项目同样以 MIT 协议开源，版权声明见 [LICENSE](LICENSE)。

GiWiFi、GiWiFi 校园助手、河南地矿职业学院及相关网络标识归各自权利人所有；本项目与学校及 GiWiFi 官方无关，不代表官方立场。

## 免责声明

本项目仅供学习交流与个人已授权账号的便捷认证使用。请勿用于绕过任何网络管理策略或未授权访问。因使用本软件产生的任何后果由使用者自行承担；校园网账号密码以明文保存在本机（关闭「记住账号」则不保存），请自行评估设备安全。
