#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""发版后把最新 APK 与 updates.atom 同步到分发仓，供下载器订阅。

分发仓：zjh1934/nianbai-apk（与老听本的 ting-ben-apk 同构）。
订阅链接 v0.2.0 起固定用 **raw.githubusercontent.com/main**：
jsdelivr 的 @main / 无别名 / @latest 这类「可变引用」有 12h 边缘缓存，本轮实测
@main 被钉死在 v0.1.16、purge 反而拉回旧快照；而 raw / github.com/raw / @sha
三种都实时指向 v0.2.0。订阅源是**用户填一次就固定的 URL**，必须无边缘缓存 → 取 raw。
附件直链则用「无别名 + 文件名自带版本号」：`nianbai-v<版本>.apk` 每版都是全新
文件名，CDN 从没缓存过，天然不撞旧版；不需要 purge，也不怕别名钉住。
订阅链接：https://raw.githubusercontent.com/zjh1934/nianbai-apk/main/updates.atom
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
FEED_URL = f"https://raw.githubusercontent.com/{OWNER}/{DIST}/main/updates.atom"
APK_CDN = f"https://cdn.jsdelivr.net/gh/{OWNER}/{DIST}/{APK_NAME}"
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
    atom_only = os.environ.get("ATOM_ONLY") == "1"
    if atom_only:
        st, tree = api("GET", f"/repos/{OWNER}/{DIST}/git/trees/main?recursive=1")
        hit = next((i for i in tree.get("tree", []) if i.get("path") == APK_NAME), None)
        if st != 200 or not hit:
            raise SystemExit(f"ATOM_ONLY 模式找不到本版 APK {st} {hit}")
        size = hit["size"]
        raw = None
        print(f"ATOM_ONLY：复用分发仓现有 {APK_NAME}（{size} B）")
    else:
        raw = download_apk()
        size = len(raw)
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
    <link rel="enclosure" type="application/vnd.android.package-archive" length="{size}" href="{APK_CDN}"/>
    <updated>{now}</updated>
    <summary>念白 v{VER} · {APK_NAME} · {size} 字节。</summary>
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
    ]
    if raw is not None:
        entries.append({"path": APK_NAME, "mode": "100644", "type": "blob", "sha": blob(raw)})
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

    # jsdelivr purge 降级为「尽力而为」：主订阅链接走 raw（不经过 jsdelivr），
    # 附件是带版本号的新文件名（CDN 无旧缓存），两者都不依赖 purge 是否生效。
    # 保留刷一遍只为让 jsdelivr 的备用镜像尽快跟上；结果只记录，不影响自检成败。
    sha = new_commit["sha"]
    forms = (f"{DIST}@main", f"{DIST}@latest", DIST, f"{DIST}@{sha}")
    purge_ok = []
    for form in forms:
        for rel in ("updates.atom", APK_NAME):
            try:
                url = f"https://purge.jsdelivr.net/gh/{OWNER}/{form}/{rel}"
                with urllib.request.urlopen(
                    urllib.request.Request(url, headers={"User-Agent": "nianbai-feed"}),
                    timeout=60,
                ) as r:
                    purge_ok.append(form)
                    print("purge OK", form, rel, r.status)
            except Exception as e:  # noqa: BLE001
                print(f"::warning::purge 失败 {form}/{rel}: {e}")
    print(f"purge 成功形式：{sorted(set(purge_ok)) or '无'}")

    # raw 无边缘缓存，提交后直接多轮自检固定订阅链接是否指向本版。
    time.sleep(5)
    feed_ok = False
    for attempt in range(6):
        try:
            with urllib.request.urlopen(
                urllib.request.Request(FEED_URL, headers={"User-Agent": "nianbai-feed",
                                                          "Cache-Control": "no-cache"}),
                timeout=60,
            ) as r:
                body = r.read().decode("utf-8", "replace")
            feed_ok = f"念白 v{VER}" in body and APK_NAME in body
            print(f"订阅源自检 {attempt + 1}/6：HTTP {r.status} 指向本版={feed_ok}")
            if feed_ok:
                break
        except Exception as e:  # noqa: BLE001
            print(f"订阅源自检 {attempt + 1}/6 跳过：{e}")
        time.sleep(10)
    if not feed_ok:
        print(f"::error::主订阅链接仍可能停在旧版本（期望 v{VER}）")
    # jsdelivr 无别名镜像只作参考探针（12h 缓存不保证即时回填），仅记录、不影响自检。
    try:
        ref_url = f"https://cdn.jsdelivr.net/gh/{OWNER}/{DIST}@main/updates.atom"
        with urllib.request.urlopen(
            urllib.request.Request(ref_url, headers={"User-Agent": "nianbai-feed"}), timeout=40
        ) as r:
            ref_body = r.read().decode("utf-8", "replace")
        print(f"参考：jsdelivr @main 指向本版={('念白 v' + VER) in ref_body}（仅记录，不影响自检）")
    except Exception as e:  # noqa: BLE001
        print(f"参考：jsdelivr @main 探针跳过 {e}")
    # 订阅源指向本版还不够——atom 里的 enclosure 直链也必须真能下。
    # 附件用「无别名 + 版本文件名」，每版都是 CDN 没缓存过的新路径，实测 206+PK。
    apk_ok = False
    for attempt in range(3):
        try:
            req = urllib.request.Request(APK_CDN, headers={
                "User-Agent": "nianbai-feed", "Range": "bytes=0-3"})
            with urllib.request.urlopen(req, timeout=60) as r:
                head = r.read(4)
            apk_ok = head[:2] == b"PK" and r.status in (200, 206)
            print(f"附件直链自检 {attempt + 1}/3：HTTP {r.status} 头 {head!r} 可达={apk_ok}")
            if apk_ok:
                break
        except Exception as e:  # noqa: BLE001
            print(f"附件直链自检 {attempt + 1}/3 跳过：{e}")
        time.sleep(6)
    if not apk_ok:
        print(f"::error::订阅源附件直链不可达：{APK_CDN}")
    print(f"参考：jsdelivr purge 成功形式={sorted(set(purge_ok))}")
    step_summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if step_summary:
        with open(step_summary, "a", encoding="utf-8") as f:
            f.write(f"- 订阅源自检指向本版：{feed_ok}\n")
            f.write(f"- 附件直链自检 206+PK：{apk_ok}\n")
            f.write(f"- purge 成功形式：{sorted(set(purge_ok))}\n")

    print("订阅链接（固定）：" + FEED_URL)
    print("附件直链：" + APK_CDN)
    print("APK 字节：" + str(size))


if __name__ == "__main__":
    main()
