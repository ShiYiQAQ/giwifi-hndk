#!/bin/bash
# 一键重建 iOS IPA：触发 GitHub Actions -> 等待 -> 下载到 dist/
# 用法：GITHUB_TOKEN=ghp_xxx bash tools/rebuild_ipa.sh
set -uo pipefail

: "${GITHUB_TOKEN:?请设置 GITHUB_TOKEN 环境变量}"
OWNER=ShiYiQAQ
REPO=giwifi-hndk
WF=ios-ipa.yml
API=https://api.github.com
DIR="$(cd "$(dirname "$0")/.." && pwd)"

api() {  # api METHOD PATH [BODY]
  local m=$1 p=$2 b=${3:-}
  if [ -n "$b" ]; then
    curl -s --max-time 60 -X "$m" "$API$p" \
      -H "Authorization: token $GITHUB_TOKEN" \
      -H "Accept: application/vnd.github+json" \
      -H "Content-Type: application/json" -d "$b"
  else
    curl -s --max-time 60 -X "$m" "$API$p" \
      -H "Authorization: token $GITHUB_TOKEN" \
      -H "Accept: application/vnd.github+json"
  fi
}

echo "== 触发构建 =="
api POST "/repos/$OWNER/$REPO/actions/workflows/$WF/dispatches" \
  '{"ref":"main","inputs":{"configuration":"Release","clean_build":"false"}}' >/dev/null

echo "== 等待任务创建 =="
sleep 6
RUN_ID=$(api GET "/repos/$OWNER/$REPO/actions/runs?per_page=1" |
  python -c "import json,sys;print(json.load(sys.stdin)['workflow_runs'][0]['id'])")
echo "   run id = $RUN_ID"

echo "== 监控（约 3~5 分钟）=="
GITHUB_TOKEN="$GITHUB_TOKEN" RUN_ID="$RUN_ID" python "$DIR/tools/watch_run.py"
STATUS=$?

if [ $STATUS -ne 0 ]; then
  echo "构建失败，最近日志："
  JOB=$(api GET "/repos/$OWNER/$REPO/actions/runs/$RUN_ID/jobs" |
    python -c "import json,sys;print(json.load(sys.stdin)['jobs'][0]['id'])")
  curl -sL -H "Authorization: token $GITHUB_TOKEN" \
    "$API/repos/$OWNER/$REPO/actions/jobs/$JOB/logs" |
    grep -E "error:|##\[error\]" | head -20
  exit 1
fi

echo "== 下载产物 =="
ART=$(api GET "/repos/$OWNER/$REPO/actions/runs/$RUN_ID/artifacts" |
  python -c "
import json,sys
for a in json.load(sys.stdin)['artifacts']:
    if a['name']=='GiWiFi-unsigned-ipa': print(a['id']); break
")
mkdir -p "$DIR/dist"
curl -sL --max-time 300 -H "Authorization: token $GITHUB_TOKEN" \
  "$API/repos/$OWNER/$REPO/actions/artifacts/$ART/zip" -o "$DIR/dist/ipa.zip"
unzip -o -q "$DIR/dist/ipa.zip" -d "$DIR/dist" && rm -f "$DIR/dist/ipa.zip"
ls -lh "$DIR/dist"/*.ipa
echo "完成：$DIR/dist/GiWiFi-unsigned.ipa"
