#!/usr/bin/env python3
"""通过 GitHub Git Data API 把本地 git 索引里的文件直接写进远端仓库。

背景：本机到 github.com:443 的 CONNECT 被代理拦（502），git push 走不通；
但 api.github.com 可达，所以用 blob/tree/commit/ref 四步把整棵树写上去。
"""
import base64
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request

TOKEN = os.environ.get("GITHUB_TOKEN")
if not TOKEN:
    sys.exit("缺少 GITHUB_TOKEN")

OWNER = os.environ.get("GH_OWNER", "ShiYiQAQ")
REPO = os.environ.get("GH_REPO", "giwifi-hndk")
BRANCH = os.environ.get("GH_BRANCH", "main")
API = "https://api.github.com"
MSG = os.environ.get("GH_MSG", "河南地矿职业学院 GiWiFi 认证客户端：三端实现与 iOS 构建工作流")


def req(method, path, data=None, retries=4):
    url = API + path
    body = json.dumps(data).encode("utf-8") if data is not None else None
    last = None
    for attempt in range(retries):
        r = urllib.request.Request(url, data=body, method=method)
        r.add_header("Authorization", "token " + TOKEN)
        r.add_header("Accept", "application/vnd.github+json")
        r.add_header("User-Agent", "giwifi-ci-pusher")
        if body is not None:
            r.add_header("Content-Type", "application/json")
        try:
            with urllib.request.urlopen(r, timeout=90) as resp:
                raw = resp.read().decode("utf-8")
                return json.loads(raw) if raw.strip() else {}
        except urllib.error.HTTPError as e:
            detail = e.read().decode("utf-8", "replace")[:400]
            if e.code in (500, 502, 503, 504) and attempt < retries - 1:
                time.sleep(1.5 * (attempt + 1))
                last = f"HTTP {e.code} {detail}"
                continue
            raise RuntimeError(f"{method} {path} -> HTTP {e.code}\n{detail}")
        except Exception as e:  # 网络层
            if attempt < retries - 1:
                time.sleep(1.5 * (attempt + 1))
                last = repr(e)
                continue
            raise RuntimeError(f"{method} {path} -> {e!r}")
    raise RuntimeError(f"{method} {path} 重试耗尽: {last}")


def staged_files():
    out = subprocess.run(
        ["git", "ls-files", "-s"],
        cwd=os.environ.get("REPO_DIR", "."),
        capture_output=True, text=True, check=True,
    ).stdout
    files = []
    for line in out.splitlines():
        if not line.strip():
            continue
        meta, path = line.split("\t", 1)
        mode = meta.split()[0]
        files.append((mode, path))
    return files


def main():
    repo_dir = os.environ.get("REPO_DIR", ".")
    files = staged_files()
    print(f"共 {len(files)} 个文件待写入")

    tree = []
    for i, (mode, path) in enumerate(files, 1):
        full = os.path.join(repo_dir, path)
        with open(full, "rb") as f:
            content = base64.b64encode(f.read()).decode("ascii")
        res = req("POST", f"/repos/{OWNER}/{REPO}/git/blobs",
                  {"content": content, "encoding": "base64"})
        tree.append({
            "path": path,
            "mode": "100755" if mode == "100755" else "100644",
            "type": "blob",
            "sha": res["sha"],
        })
        if i % 15 == 0 or i == len(files):
            print(f"  blob {i}/{len(files)}")

    res = req("POST", f"/repos/{OWNER}/{REPO}/git/trees", {"tree": tree})
    tree_sha = res["sha"]
    print("tree:", tree_sha)

    parents = []
    try:
        head = req("GET", f"/repos/{OWNER}/{REPO}/git/ref/heads/{BRANCH}")
        parents = [head["object"]["sha"]]
        print("已有 head，作为父提交:", parents[0][:10])
    except RuntimeError:
        print("远端为空，创建首个提交")

    commit = req("POST", f"/repos/{OWNER}/{REPO}/git/commits",
                 {"message": MSG, "tree": tree_sha, "parents": parents})
    print("commit:", commit["sha"])

    if parents:
        req("PATCH", f"/repos/{OWNER}/{REPO}/git/refs/heads/{BRANCH}",
            {"sha": commit["sha"], "force": True})
    else:
        req("POST", f"/repos/{OWNER}/{REPO}/git/refs",
            {"ref": f"refs/heads/{BRANCH}", "sha": commit["sha"]})
    print(f"分支 {BRANCH} 已指向 {commit['sha'][:10]}")


if __name__ == "__main__":
    main()
