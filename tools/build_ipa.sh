#!/bin/bash
# 在 macOS 上构建 iOS 安装包（Xcode 15+）。
#
# 用法：
#   ./tools/build_ipa.sh            # 已签名 Development 包，可直接装到自己的设备
#   ./tools/build_ipa.sh unsigned   # 未签名包，交给爱思助手重签
#
# 已签名模式需要在 Xcode 里选好 Team（Signing & Capabilities → 自动签名）。

set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

MODE="${1:-signed}"
ARCHIVE="build/GiWiFi.xcarchive"
OUT="dist"

mkdir -p "$OUT"

echo "==> 归档（$MODE）"
if [ "$MODE" = "unsigned" ]; then
  xcodebuild \
    -project ios/GiWiFi.xcodeproj \
    -scheme GiWiFi \
    -configuration Release \
    -sdk iphoneos \
    -destination 'generic/platform=iOS' \
    -archivePath "$ARCHIVE" \
    CODE_SIGN_IDENTITY="" \
    CODE_SIGNING_REQUIRED=NO \
    CODE_SIGNING_ALLOWED=NO \
    archive
else
  xcodebuild \
    -project ios/GiWiFi.xcodeproj \
    -scheme GiWiFi \
    -configuration Release \
    -sdk iphoneos \
    -destination 'generic/platform=iOS' \
    -archivePath "$ARCHIVE" \
    -allowProvisioningUpdates \
    archive
fi

APP="$ARCHIVE/Products/Applications/GiWiFi.app"
if [ ! -d "$APP" ]; then
  echo "归档产物缺失：$APP" >&2
  exit 1
fi

if [ "$MODE" = "unsigned" ]; then
  echo "==> 打包未签名 IPA"
  rm -rf build/Payload
  mkdir -p build/Payload
  cp -R "$APP" build/Payload/
  (cd build && zip -qry "$ROOT/$OUT/GiWiFi-unsigned.ipa" Payload)
  echo "完成：$OUT/GiWiFi-unsigned.ipa"
  echo "下一步：用爱思助手「IPA 签名」→ 选择本文件 → 选自己的证书 → 安装。"
else
  echo "==> 导出已签名 IPA"
  cat > build/ExportOptions.plist <<'PLIST'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>method</key>
  <string>development</string>
  <key>signingStyle</key>
  <string>automatic</string>
  <key>stripSwiftSymbols</key>
  <true/>
  <key>compileBitcode</key>
  <false/>
  <key>destination</key>
  <string>export</string>
</dict>
</plist>
PLIST
  xcodebuild -exportArchive \
    -archivePath "$ARCHIVE" \
    -exportOptionsPlist build/ExportOptions.plist \
    -exportPath "$OUT" \
    -allowProvisioningUpdates

  IPA="$(find "$OUT" -maxdepth 1 -name '*.ipa' | head -1)"
  echo "完成：$IPA"
fi
