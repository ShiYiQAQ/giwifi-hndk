# GiWiFi 校园网一键认证（Android / iOS / Windows 桌面）

把原 Flutter 版 GiWiFi 认证客户端重写为三端原生实现：
**Java（Android）**、**SwiftUI（iOS）**、**Electron（Windows 桌面）**，
协议逻辑三端共用同一套（AES-128-CBC 零填充 + 门户会话），界面各自按平台规范重做，
手机 / 平板 / 桌面窗口都做了宽度适配。

> 上网账号为**手机号**（不是学号/工号），密码为校园网密码。

默认面向 **河南地矿职业学院（校本部）**：

| 项 | 值 |
| --- | --- |
| 认证门户 | `http://172.19.1.11/gportal/web/login?wlanacname=GiWiFi_HNDK&wlanuserip=172.17.32.239` |
| AC 名称（wlanacname） | `GiWiFi_HNDK` |
| 本机上网 IP（wlanuserip） | `172.17.32.239` |

门户地址支持**整串粘贴**：程序会自动解析出 `协议+主机+端口`、`wlanacname` 与 `wlanuserip`，
多余路径不会影响认证。

## 功能对照

与原版 `giwifi-master`（Flutter）完全对齐：

- 一键认证：拉登录页 → 收集隐藏域 → AES-128-CBC + ZeroPadding 加密 → `POST /gportal/Web/loginAction`
- `status=1` 后仍会轮询 logout 页复核设备是否真实上线（避免“密码错误也显示成功”）
- `resultCode=124`：弹出确认，提交换绑（resultData）→ 冷却 6 秒 → 自动再次认证
- `resultCode=40`：跟随服务器跳转后重试
- 已在线：不信任“已在线即密码正确”，询问后下线切换，冷却后重新认证
- 频率限制（“请 5 秒后再试”/“频繁”）：自动冷却重试，最多 6 轮
- 在线状态检测、在线时长（HH:MM:SS）、注销
- 设备类型预设（电脑 / 安卓 / iPhone / iPad / 自定义 UA），决定 `device_type`、`device_os_type`、`is_mobile`
- 认证记录（最近 50 条，可复制、可清空）
- 主题：跟随系统 / 浅色 / 深色，5 套主色，深色下可选纯黑
- 认证全过程可中断（断开连接即取消）

## 目录

```
android/                       # Android 原生工程（Gradle + AGP 8.5.2，minSdk 24 / target 34）
  app/src/main/java/com/lnnu/giwifi/
    net/        Aes, Form, PortalClient, AuthService, LoginOutcome, CancelToken
    data/       Settings(含门户 URL 解析), SettingsStore, DeviceProfile, LogEntry
    ui/         Palette, Ui, Glyph, RingView, StatusPage, SettingsPage, LogsPage, BottomBar
    AppState.java            全局状态 + 认证编排
    MainActivity.java        单 Activity + 三页 + 平板宽度收敛
ios/                           # iOS SwiftUI 工程（Xcode 15+，iOS 17+）
  GiWiFi.xcodeproj            # 由 tools/gen_xcodeproj.py 生成
  GiWiFi/
    Core/       Aes, Form, PortalClient, AuthService, LoginOutcome, PortalError
    Data/       Settings, SettingsStore, DeviceProfile, LogEntry
    UI/         Palette, AppState, Components, StatusRing, StatusView, SettingsView, LogsView, RootView
desktop/                       # Windows 桌面工程（Electron 33 + electron-builder）
  src/main/     net/(aes, form, portal, auth), store, main, preload
  src/renderer/ index.html, style.css, app.js
tools/                         # 图标与工程文件生成脚本（纯 Python，无第三方依赖）
dist/GiWiFi-1.0.0-hndk.apk     # Android 已签名正式包（1.4 MB）
dist/GiWiFi-1.0.0-win-x64.exe  # Windows 单文件免安装版（71 MB）
docs/screenshots/              # 实机截图
```

## Android 构建

环境：JDK 17 + Android SDK（platform 34、build-tools 34.0.0）。

```bash
cd android
./gradlew assembleDebug      # 或 assembleRelease
```

本仓库已带一个 `.toolchain/`（JDK17 + SDK + Gradle 8.7），可直接用：

```bash
cd android
export JAVA_HOME="$PWD/../.toolchain/jdk17.0.21_1"
export ANDROID_HOME="$PWD/../.toolchain/sdk"
../.toolchain/gradle-8.7/bin/gradle assembleRelease
```

签名：`android/keystore.properties` + `android/giwifi-release.jks`
（口令 `giwifi2024`，别名 `giwifi`；正式发布请换成自己的密钥）。

产物：`android/app/build/outputs/apk/release/app-release.apk`（约 1.4 MB，已启用 R8 + 资源压缩）。

## iOS 构建

iOS 只能在没有 Windows 的环境里编译：

1. macOS + Xcode 15 及以上；
2. 打开 `ios/GiWiFi.xcodeproj`；
3. 在 *Signing & Capabilities* 里选自己的 Team（Bundle ID 默认 `com.hndk.giwifi`）；
4. 选 iPhone / iPad 模拟器或真机运行。

注意事项（已写进 Info.plist）：

- 门户是明文 HTTP，所以开了 `NSAllowsArbitraryLoads` 与 `NSAllowsLocalNetworking`；
- 支持 iPhone 竖屏 + iPad 四向，iPad 上内容列收在 660pt 居中；
- 网络层用 `URLSession` + 阻止自动重定向的 delegate，手工按浏览器语义逐跳跟随，
  每个会话独立 Cookie 容器，`close()` 即清空 Cookie。

### 没有 Mac 时怎么出 IPA（GitHub Actions 一键）

iOS 可执行文件只能由 iOS SDK 产出，Windows 上无法生成。仓库已内置
`.github/workflows/ios-ipa.yml`：在 GitHub 的 macOS runner 上归档并打包**未签名 IPA**。

**第一次使用：**

```bash
git remote add origin https://github.com/<你的用户名>/giwifi.git
git push -u origin main
```

**之后每次出包（两种方式）：**

1. 网页点一下：仓库 → **Actions** → 左侧 `Build iOS IPA` → 右上 **Run workflow**
   （可勾选 `clean_build` 清缓存重编）→ 约 3–5 分钟后在本次运行的 **Artifacts** 里下载
   `GiWiFi-unsigned-ipa`。
2. 打 tag 自动发版：`git tag v1.0.0 && git push origin v1.0.0`
   → 构建完成后自动创建 Release，IPA 直接挂在附件里。

工作流要点：

- `CODE_SIGNING_ALLOWED=NO`：完全跳过签名，所以**不需要 Apple 开发者账号、不需要证书**
- `CURRENT_PROJECT_VERSION=${{ github.run_number }}`：每次构建版本号自增，不会覆盖安装
- 构建摘要里会打印 IPA 大小、Bundle ID、版本号
- 失败时自动上传 `xcode-build-logs`，把日志发我即可定位

**安装到 iPhone：** 爱思助手 → 应用 → 导入 IPA → 右键应用「使用 Apple ID 签名」→ 安装。
爱思只负责签名和安装、不负责编译；免费 Apple ID 签名的应用 7 天后需重新签名。

另一条路是 **xtool**（WSL2 里装 Swift Linux 工具链 + iOS SDK 交叉编译，可直连设备安装），
适合想全本地离线出包的情况，但需要自己准备 WSL2 环境。

如果改动 iOS 源文件结构，重新生成工程：

```bash
python tools/gen_xcodeproj.py
```

## Windows 桌面构建

环境：Node 18+（无需 Java / Android SDK）。

```bash
cd desktop
npm install                   # 国内可加 ELECTRON_MIRROR=https://npmmirror.com/mirrors/electron/
npm start                     # 开发运行
npm run dist                  # 产出 dist/GiWiFi-1.0.0-win-x64.exe（便携单文件）
```

- 便携版双击即用，首次启动会自解压到临时目录，不写注册表、不装服务。
- 配置与记录存放在 `%APPDATA%/GiWiFi/settings.json` 与 `logs.json`。
- 若在 Windows 上打包报 `winCodeSign` 符号链接权限错误，本项目已用
  `"signAndEditExecutable": false` 规避；exe 图标仍由 NSIS stub 携带。

## 界面

Android：

| 状态 | 设置 |
| --- | --- |
| ![](docs/screenshots/android-status.png) | ![](docs/screenshots/android-settings.png) |

Windows 桌面：

| 状态 | 设置 |
| --- | --- |
| ![](docs/screenshots/desktop-status.png) | ![](docs/screenshots/desktop-settings.png) |

| 深色 | 记录 |
| --- | --- |
| ![](docs/screenshots/desktop-dark.png) | ![](docs/screenshots/desktop-logs.png) |

平板与错误态：`docs/screenshots/tablet.png`、`docs/screenshots/error-banner.png`

设计要点：

- 状态圆环 176dp：在线时满环渐变 + 呼吸光晕，认证中转不定长弧；
- 主卡只在顶部叠一层极淡主色，文字始终用正文色，保证对比度（深色下同理）；
- 手机：内容列 = 屏宽；平板 / 大屏：内容列收敛到 640dp 居中（iOS 660pt）；
- 全部 UI 由代码构建（Android 无布局 XML、无图标资源，图标用 `Glyph` 现画）。

## 免责

非学校官方软件，仅用于本人已获授权的账号；账号密码只保存在本机，认证请求直接发往填写的门户。
