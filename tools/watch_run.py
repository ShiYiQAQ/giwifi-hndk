#!/usr/bin/env python3
"""轮询 GitHub Actions run，直到成功/失败，打印每个 step 的进展。"""
import json
import os
import sys
import time
import urllib.request

TOKEN = os.environ["GITHUB_TOKEN"]
OWNER, REPO = "ShiYiQAQ", "giwifi-hndk"
RUN_ID = os.environ["RUN_ID"]
API = "https://api.github.com"


def get(path):
    r = urllib.request.Request(API + path, method="GET")
    r.add_header("Authorization", "token " + TOKEN)
    r.add_header("Accept", "application/vnd.github+json")
    r.add_header("User-Agent", "giwifi-ci-watch")
    for attempt in range(4):
        try:
            with urllib.request.urlopen(r, timeout=60) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except Exception:
            if attempt == 3:
                raise
            time.sleep(2)


deadline = time.time() + 30 * 60
seen = set()
last_line = ""
while time.time() < deadline:
    run = get(f"/repos/{OWNER}/{REPO}/actions/runs/{RUN_ID}")
    status, concl = run["status"], run["conclusion"]
    jobs = get(f"/repos/{OWNER}/{REPO}/actions/runs/{RUN_ID}/jobs")["jobs"]
    for j in jobs:
        for s in j.get("steps", []):
            key = (j["name"], s["name"], s["status"], s.get("conclusion"))
            if key in seen:
                continue
            seen.add(key)
            mark = {"success": "OK", "failure": "FAIL", "skipped": "SKIP"}.get(
                s.get("conclusion") or "", "")
            if mark or s["status"] == "in_progress":
                line = f"[{s['status']:<11}] {s['name']} {mark}"
                if line != last_line:
                    print(line, flush=True)
                    last_line = line
    print(f"-- run status={status} concl={concl}", flush=True)
    if status == "completed":
        print(f"RESULT={concl}", flush=True)
        sys.exit(0 if concl == "success" else 1)
    time.sleep(20)

print("TIMEOUT", flush=True)
sys.exit(2)
