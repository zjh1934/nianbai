#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""发版后把最新 APK 与 updates.atom 同步到分发仓，供下载器订阅。

分发仓：zjh1934/nianbai-apk（与老听本的 ting-ben-apk 同构，走 jsdelivr 国内可达）。
订阅链接：https://cdn.jsdelivr.net/gh/zjh1934/nianbai-apk@main/updates.atom
"""
import base64
import datetime
import html
import json
import os
import pathlib
import time
import urllib.error
import urllib.request

OWNER = "zjh1934"
SRC = "nianbai"
DIST = "nianbai-apk"
PAT = os.environ.get("DIST_PAT") or os.environ.get("GH_PAT") or ""
ROOT = pathlib.Path(__file__).resolve().parents[1]
VER = (ROOT / "version.txt").read_text(encoding="utf-8").strip()
APK_NAME = f"nianbai-v{VER}.apk"
FEED_URL = f"https://cdn.jsdelivr.net/gh/{OWNER}/{DIST}@main/updates.atom"
APK_CDN = f"https://cdn.jsdelivr.net/gh/{OWNER}/{DIST}@main/{APK_NAME}"
RELEASE_APK = (
    f"https://github.com/{OWNER}/{SRC}/releases/download/v{VER}/{APK_NAME}"
)


def api(method, path, data=None, token=PAT, timeout=300):
    url = "https://api.github.com" + path
    body = json.dumps(data).encode() if data is not None else None
    req = urllib.request.Request(
        url, data=body, method=method,
        headers={
            "Authorization": f"Bearer {token}",
            "Accept": "application/vnd.github+json",
            "Content-Type": "application/json",
            "User-Agent": "nianbai-feed",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read()
            return r.status, json.loads(raw or b"{}")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"{}")


def download_apk():
    last = None
    for i in range(6):
        try:
            req = urllib.request.Request(
                RELEASE_APK, headers={"User-Agent": "nianbai-feed"}
            )
            with urllib.request.urlopen(req, timeout=300) as r:
                raw = r.read()
            if raw[:2] == b"PK" and len(raw) > 1_000_000:
                print(f"APK 下载成功 {len(raw)} B（第 {i + 1} 次）")
                return raw
            last = f"字节不对 {len(raw)}"
        except Exception as e:  # noqa: BLE001
            last = str(e)
        print(f"APK 下载重试 {i + 1}/6：{last}")
        time.sleep(8)
    raise SystemExit(f"拿不到本版 Release APK：{last}")


def ensure_repo():
    st, _ = api("GET", f"/repos/{OWNER}/{DIST}")
    if st == 200:
        print("分发仓已存在")
        return
    st, out = api("POST", "/user/repos", {
        "name": DIST,
        "description": "念白安装包分发 · 下载器订阅源",
        "public": True,
        "auto_init": True,
    })
    if st not in (200, 201):
        raise SystemExit(f"建分发仓失败 {st} {out}")
    print("分发仓已创建")
    time.sleep(3)


def main():
    if not PAT:
        raise SystemExit("缺 DIST_PAT")
    raw = download_apk()
    ensure_repo()

    now = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    atom = f'''<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns="http://www.w3.org/2005/Atom">
  <title>念白 · 安装包更新</title>
  <id>https://github.com/{OWNER}/{SRC}/releases</id>
  <link rel="self" type="application/atom+xml" href="{FEED_URL}"/>
  <link rel="alternate" type="text/html" href="https://github.com/{OWNER}/{SRC}/releases"/>
  <updated>{now}</updated>
  <entry>
    <title>念白 v{VER}</title>
    <id>https://github.com/{OWNER}/{SRC}/releases/tag/v{VER}</id>
    <link rel="alternate" type="text/html" href="https://github.com/{OWNER}/{SRC}/releases/tag/v{VER}"/>
    <link rel="enclosure" type="application/vnd.android.package-archive" length="{len(raw)}" href="{APK_CDN}"/>
    <updated>{now}</updated>
    <summary>念白 v{VER} · {APK_NAME} · {len(raw)} 字节。</summary>
    <content type="text">{html.escape('念白 v' + VER + ' 最新安装包')}</content>
  </entry>
</feed>
'''
    if 'rel="enclosure"' not in atom or APK_NAME not in atom:
        raise SystemExit("atom 缺 enclosure")

    readme = (
        f"# 念白安装包分发\n\n"
        f"每次发版提供 `{APK_NAME}`，订阅源 `updates.atom` 的附件指向它。\n\n"
        f"订阅链接：`{FEED_URL}`\n\n"
        f"源码与 CI 在 {OWNER}/{SRC}。\n"
    )

    def blob(content: bytes):
        st, out = api("POST", f"/repos/{OWNER}/{DIST}/git/blobs", {
            "content": base64.b64encode(content).decode(), "encoding": "base64"
        })
        if st not in (200, 201):
            raise SystemExit(f"blob 失败 {st} {out}")
        return out["sha"]

    st, ref = api("GET", f"/repos/{OWNER}/{DIST}/git/ref/heads/main")
    if st != 200:
        raise SystemExit(f"读 main 失败 {st} {ref}")
    parent = ref["object"]["sha"]
    st, commit = api("GET", f"/repos/{OWNER}/{DIST}/git/commits/{parent}")
    base_tree = commit["tree"]["sha"]

    # 删掉所有历史 APK（保留 README / atom 会在 tree 里覆盖）
    st, tree = api("GET", f"/repos/{OWNER}/{DIST}/git/trees/{base_tree}?recursive=1")
    entries = []
    if st == 200:
        for it in tree.get("tree", []):
            path = it.get("path", "")
            if path.startswith("nianbai-v") and path.endswith(".apk") and path != APK_NAME:
                entries.append({"path": path, "mode": "100644", "type": "blob", "sha": None})
    entries += [
        {"path": "README.md", "mode": "100644", "type": "blob",
         "sha": blob(readme.encode("utf-8"))},
        {"path": "updates.atom", "mode": "100644", "type": "blob",
         "sha": blob(atom.encode("utf-8"))},
        {"path": APK_NAME, "mode": "100644", "type": "blob", "sha": blob(raw)},
    ]
    st, new_tree = api("POST", f"/repos/{OWNER}/{DIST}/git/trees",
                       {"base_tree": base_tree, "tree": entries})
    if st not in (200, 201):
        raise SystemExit(f"建 tree 失败 {st} {new_tree}")
    st, new_commit = api("POST", f"/repos/{OWNER}/{DIST}/git/commits", {
        "message": f"念白 v{VER} 安装包与订阅源 [skip ci]",
        "tree": new_tree["sha"],
        "parents": [parent],
    })
    if st not in (200, 201):
        raise SystemExit(f"建 commit 失败 {st} {new_commit}")
    st, out = api("PATCH", f"/repos/{OWNER}/{DIST}/git/refs/heads/main",
                  {"sha": new_commit["sha"], "force": False})
    if st != 200:
        raise SystemExit(f"更新 main 失败 {st} {out}")

    # 刷新 jsdelivr 缓存（atom 与 APK 都要）
    for rel in ("updates.atom", APK_NAME):
        try:
            url = f"https://purge.jsdelivr.net/gh/{OWNER}/{DIST}@main/{rel}"
            with urllib.request.urlopen(
                urllib.request.Request(url, headers={"User-Agent": "nianbai-feed"}),
                timeout=60,
            ) as r:
                print("purge", rel, r.status)
        except Exception as e:  # noqa: BLE001
            print("purge", rel, "跳过：", e)

    print("订阅链接：" + FEED_URL)
    print("附件直链：" + APK_CDN)
    print("APK 字节：" + str(len(raw)))


if __name__ == "__main__":
    main()
