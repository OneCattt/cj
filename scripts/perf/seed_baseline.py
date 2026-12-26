#!/usr/bin/env python3
from __future__ import annotations
"""
Issue #72: 可重复的负载基线与业务对照样本生成器。
仅针对本地/自建测试副本运行，绝不访问生产环境，不触发真实邮件或第三方付费调用。

构建数据规模：
- 2 个工作空间（ws-perf-a、ws-perf-b），共 3 个站点：
  - ws-perf-a: site-a1（1,000 个产品，列表带 20 张不同图片；中英文/西语双语；草稿与已发布差异；公开与未发布产品对照）
  - ws-perf-a: site-a2（与 site-a1 同路径 /、/products，共享同一工作空间素材库但仅部分发布）
  - ws-perf-b: site-b1（跨工作空间同路径 /、/products，用于跨空间/跨站隔离校验）
- 生成一份可直接被 run_load_test.py 消费的 JSON 样本清单（默认输出到 scripts/perf/baseline-fixture.json）。
"""

import argparse
import base64
import json
import os
import struct
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import zlib


def make_tiny_png(r: int, g: int, b: int, width: int = 32, height: int = 32) -> bytes:
    """生成合法的无压缩依赖 PNG 图片，每张颜色不同保证 SHA-256 唯一。"""
    def chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    raw = bytearray()
    for y in range(height):
        raw.append(0)
        for x in range(width):
            raw.extend([(r + x * 3) & 255, (g + y * 5) & 255, (b + x + y) & 255])

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", ihdr)
        + chunk(b"IDAT", zlib.compress(bytes(raw), level=6))
        + chunk(b"IEND", b"")
    )


def http_json(base_url: str, method: str, path: str, token: str | None = None, body: dict | None = None, timeout: int = 30):
    url = base_url.rstrip("/") + path
    headers = {"Accept": "application/json"}
    data = None
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", errors="replace")
        try:
            parsed = json.loads(raw)
        except Exception:
            parsed = {"raw": raw}
        return e.code, parsed


def http_upload_png(base_url: str, token: str, site_id: str, filename: str, png_bytes: bytes, upload_key: str):
    boundary = "----CjPerfBoundary987654321"
    parts = [
        (
            f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"{filename}\"\r\n"
            f"Content-Type: image/png\r\n\r\n"
        ).encode()
        + png_bytes
        + b"\r\n",
        f"--{boundary}--\r\n".encode(),
    ]
    body = b"".join(parts)
    qs = urllib.parse.urlencode({"folder": "perf-baseline", "uploadRequestKey": upload_key})
    req = urllib.request.Request(
        f"{base_url.rstrip('/')}/api/workspace/sites/{site_id}/media/images?{qs}",
        data=body,
        headers={
            "Authorization": f"Bearer {token}",
            "Content-Type": f"multipart/form-data; boundary={boundary}",
        },
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))["data"]


def login(base_url: str, path: str, username: str, password: str) -> str:
    status, res = http_json(base_url, "POST", path, body={"username": username, "password": password})
    if status != 200 or res.get("code") != 0:
        raise RuntimeError(f"Login failed for {username}: {status} {res}")
    return res["data"]["accessToken"]


def ensure_enterprise(base_url: str, admin_token: str, name: str, username: str, password: str, req_key: str) -> dict:
    status, res = http_json(
        base_url,
        "POST",
        "/api/platform/enterprises",
        token=admin_token,
        body={
            "enterpriseName": name,
            "username": username,
            "password": password,
            "requestKey": req_key,
        },
    )
    if status == 200 and res.get("code") == 0:
        return res["data"]
    # 已存在时查列表返回
    _, lst = http_json(base_url, "GET", "/api/platform/enterprises", token=admin_token)
    for item in lst.get("data", []):
        if item.get("username") == username:
            return item
    raise RuntimeError(f"Failed to onboard enterprise {username}: {status} {res}")


def ensure_site(base_url: str, ws_token: str, name: str, req_key: str) -> dict:
    status, res = http_json(
        base_url,
        "POST",
        "/api/workspace/sites",
        token=ws_token,
        body={"name": name, "templateCode": "default-export", "requestKey": req_key},
    )
    if status == 200 and res.get("code") == 0:
        return res["data"]
    _, dash = http_json(base_url, "GET", "/api/workspace/dashboard", token=ws_token)
    for s in dash["data"]["sites"]:
        if s["name"] == name:
            return s
    raise RuntimeError(f"Failed to create site {name}: {status} {res}")


def get_home_page(base_url: str, ws_token: str, site_id: str) -> dict:
    _, detail = http_json(base_url, "GET", f"/api/workspace/sites/{site_id}", token=ws_token)
    pages = detail["data"]["pages"]
    for p in pages:
        if p.get("home") or p.get("path") == "/":
            return p
    return pages[0]


def main():
    parser = argparse.ArgumentParser(description="Seed Issue #72 load test baseline dataset")
    parser.add_argument("--backend-url", default="http://127.0.0.1:8080")
    parser.add_argument("--admin-user", default="admin")
    parser.add_argument("--admin-pass", default="Admin@123456")
    parser.add_argument("--product-count", type=int, default=1000)
    parser.add_argument("--image-count", type=int, default=20)
    parser.add_argument("--output", default="scripts/perf/baseline-fixture.json")
    args = parser.parse_args()

    if "prod" in args.backend_url.lower():
        raise SystemExit("Refusing to seed against a URL containing 'prod'.")

    t0 = time.time()
    print(f"[seed] Connecting to {args.backend_url} ...")
    admin_token = login(args.backend_url, "/api/platform/auth/login", args.admin_user, args.admin_pass)

    # 1. 创建 2 个测试工作空间（Workspace A 扩容至 2 站，Workspace B 1 站）
    ent_a = ensure_enterprise(args.backend_url, admin_token, "压测企业A", "perf-alpha@test.local", "Perf@123456", "perf-ent-alpha-v1")
    ent_b = ensure_enterprise(args.backend_url, admin_token, "压测企业B", "perf-beta@test.local", "Perf@123456", "perf-ent-beta-v1")

    http_json(
        args.backend_url,
        "PATCH",
        f"/api/platform/workspaces/{ent_a['workspaceId']}/quotas",
        token=admin_token,
        body={"maxSites": 3, "maxLanguagesPerSite": 5, "reason": "Issue #72 负载基线双站对照"},
    )
    http_json(
        args.backend_url,
        "PATCH",
        f"/api/platform/workspaces/{ent_b['workspaceId']}/quotas",
        token=admin_token,
        body={"maxSites": 2, "maxLanguagesPerSite": 5, "reason": "Issue #72 负载基线跨空间对照"},
    )

    token_a = login(args.backend_url, "/api/workspace/auth/login", "perf-alpha@test.local", "Perf@123456")
    token_b = login(args.backend_url, "/api/workspace/auth/login", "perf-beta@test.local", "Perf@123456")

    # 2. 创建 3 个站点（两工作空间三站，同路径 / 与 /products）
    site_a1 = ensure_site(args.backend_url, token_a, "PerfSite-A1-1000Prods", "perf-site-a1-v1")
    site_a2 = ensure_site(args.backend_url, token_a, "PerfSite-A2-SharedMedia", "perf-site-a2-v1")
    site_b1 = ensure_site(args.backend_url, token_b, "PerfSite-B1-Isolated", "perf-site-b1-v1")

    # 3. 启用双语（en + es）并发布首页（带草稿/已发布差异）
    for tok, site, marker in [
        (token_a, site_a1, "ALPHA_MAIN_SITE_V1"),
        (token_a, site_a2, "ALPHA_SECOND_SITE_V1"),
        (token_b, site_b1, "BETA_ISOLATED_SITE_V1"),
    ]:
        http_json(args.backend_url, "PUT", f"/api/workspace/sites/{site['id']}/languages", token=tok, body={"langCodes": ["en", "es"]})
        home = get_home_page(args.backend_url, tok, site["id"])
        _, draft_res = http_json(args.backend_url, "GET", f"/api/workspace/sites/{site['id']}/pages/{home['id']}/draft", token=tok)
        cur_ver = draft_res["data"]["draftVersion"]
        pub_blocks = json.dumps([
            {"id": "hero-1", "type": "hero-banner", "props": {"headline": f"{marker} Export Catalog", "subheadline": "Verified published snapshot"}},
            {"id": "prod-1", "type": "product-grid", "props": {"title": f"{marker} Featured", "limit": 12}},
        ])
        http_json(
            args.backend_url,
            "PUT",
            f"/api/workspace/sites/{site['id']}/pages/{home['id']}/draft",
            token=tok,
            body={"title": f"{marker} Home", "draftBlocksJson": pub_blocks, "expectedDraftVersion": cur_ver},
        )
        # 源语言发布 + 西语增量翻译
        http_json(
            args.backend_url,
            "POST",
            f"/api/workspace/sites/{site['id']}/pages/{home['id']}/publish-with-translation",
            token=tok,
            body={"requestKey": f"perf-pub-{site['id']}-v1"},
        )
        # 制造未发布的草稿差异（线上不应提前暴露 DRAFT_SECRET）
        _, draft_after = http_json(args.backend_url, "GET", f"/api/workspace/sites/{site['id']}/pages/{home['id']}/draft", token=tok)
        draft_only_blocks = json.dumps([
            {"id": "hero-1", "type": "hero-banner", "props": {"headline": f"DRAFT_SECRET_{marker}", "subheadline": "Must not leak online"}},
        ])
        http_json(
            args.backend_url,
            "PUT",
            f"/api/workspace/sites/{site['id']}/pages/{home['id']}/draft",
            token=tok,
            body={"title": f"DRAFT_SECRET_{marker}", "draftBlocksJson": draft_only_blocks, "expectedDraftVersion": draft_after["data"]["draftVersion"]},
        )

    # 4. 为 Workspace A 上传 20 张不同公开图片 + 1 张仅草稿私有图片
    print(f"[seed] Uploading {args.image_count} distinct images + 1 private draft image for Workspace A ...")
    public_asset_ids = []
    for i in range(args.image_count):
        png = make_tiny_png((i * 17) % 250, (i * 31) % 250, (i * 47) % 250)
        asset = http_upload_png(args.backend_url, token_a, site_a1["id"], f"perf-img-{i:02d}.png", png, f"perf-img-key-{i:02d}")
        public_asset_ids.append(asset["id"])

    private_png = make_tiny_png(210, 40, 40)
    private_asset = http_upload_png(args.backend_url, token_a, site_a1["id"], "private-draft-only.png", private_png, "perf-img-private-draft")
    private_asset_id = private_asset["id"]

    # 为 Workspace B 上传 1 张独立图片
    beta_png = make_tiny_png(30, 180, 90)
    beta_asset = http_upload_png(args.backend_url, token_b, site_b1["id"], "beta-img-01.png", beta_png, "perf-beta-img-01")

    # 5. 在 site_a1 下创建并发布 1,000 个产品（轮流引用 20 张不同图片 + 多分类 + 关键词，另外建 1 个仅草稿产品引用私有图）
    _, existing_prods = http_json(args.backend_url, "GET", f"/api/workspace/sites/{site_a1['id']}/products", token=token_a)
    existing_count = len(existing_prods.get("data", []))
    categories = ["Valves", "Pumps", "Fittings", "Sensors", "Actuators"]
    published_slugs = []

    if existing_count >= args.product_count:
        print(f"[seed] site_a1 already has {existing_count} products; reusing existing dataset.")
        for p in existing_prods["data"]:
            if p.get("publishStatus") == "PUBLISHED":
                published_slugs.append(p["slug"])
    else:
        print(f"[seed] Creating & publishing {args.product_count} products on site_a1 (this runs once) ...")
        for idx in range(args.product_count):
            cat = categories[idx % len(categories)]
            img_id = public_asset_ids[idx % len(public_asset_ids)]
            req_key = f"perf-prod-a1-{idx:04d}"
            st, created = http_json(
                args.backend_url,
                "POST",
                f"/api/workspace/sites/{site_a1['id']}/products",
                token=token_a,
                body={
                    "name": f"Precision {cat} Model-{idx:04d}",
                    "modelNo": f"CJ-{cat[:3].upper()}-{idx:04d}",
                    "categoryName": cat,
                    "tags": [cat.lower(), "export-2026" if idx % 2 == 0 else "iso-grade"],
                    "description": f"Industrial {cat} unit #{idx:04d} for baseline load benchmark.",
                    "imageAssetIds": [img_id],
                    "requestKey": req_key,
                },
            )
            if st != 200 or created.get("code") != 0:
                raise RuntimeError(f"Failed creating product {idx}: {st} {created}")
            pid = created["data"]["id"]
            slug = created["data"]["slug"]
            st_pub, pub_res = http_json(
                args.backend_url,
                "POST",
                f"/api/workspace/sites/{site_a1['id']}/products/{pid}/publish",
                token=token_a,
            )
            if st_pub != 200:
                raise RuntimeError(f"Failed publishing product {idx}: {st_pub} {pub_res}")
            published_slugs.append(slug)
            if (idx + 1) % 200 == 0:
                print(f"  ... {idx + 1}/{args.product_count} products published ({time.time() - t0:.1f}s)")

    # 额外在 site_a1 建 1 个仅草稿产品引用私有图（绝不可公开访问）
    http_json(
        args.backend_url,
        "POST",
        f"/api/workspace/sites/{site_a1['id']}/products",
        token=token_a,
        body={
            "name": "DRAFT_ONLY_SECRET_VALVE",
            "modelNo": "CJ-DRAFT-9999",
            "categoryName": "Valves",
            "description": "Draft only product holding private image",
            "imageAssetIds": [private_asset_id],
            "requestKey": "perf-prod-a1-draft-only",
        },
    )

    # 在 site_a2 仅发布 1 个共享图产品（验证同空间跨站隔离：public_asset_ids[0] 在 A2 已发，public_asset_ids[1] 仅在 A1 已发、在 A2 应返回 404！）
    st_a2, p_a2 = http_json(
        args.backend_url,
        "POST",
        f"/api/workspace/sites/{site_a2['id']}/products",
        token=token_a,
        body={
            "name": "SiteA2 Shared Asset Product",
            "modelNo": "A2-001",
            "categoryName": "Pumps",
            "imageAssetIds": [public_asset_ids[0]],
            "requestKey": "perf-prod-a2-0001",
        },
    )
    if st_a2 == 200 and p_a2.get("code") == 0:
        http_json(args.backend_url, "POST", f"/api/workspace/sites/{site_a2['id']}/products/{p_a2['data']['id']}/publish", token=token_a)

    # 在 site_b1 发布 1 个独立产品
    st_b1, p_b1 = http_json(
        args.backend_url,
        "POST",
        f"/api/workspace/sites/{site_b1['id']}/products",
        token=token_b,
        body={
            "name": "Beta Isolated Product",
            "modelNo": "B1-001",
            "categoryName": "Valves",
            "imageAssetIds": [beta_asset["id"]],
            "requestKey": "perf-prod-b1-0001",
        },
    )
    if st_b1 == 200 and p_b1.get("code") == 0:
        http_json(args.backend_url, "POST", f"/api/workspace/sites/{site_b1['id']}/products/{p_b1['data']['id']}/publish", token=token_b)

    # 6. 写入访问统计样本（200 条访问事件，含跨日复访、AI 引荐与爬虫）供看板基线测试
    print("[seed] Recording 200 baseline visit events across site_a1 & site_a2 ...")
    for i in range(180):
        vid = f"perf-vis-{i % 100:03d}"
        day = "2026-12-20" if i % 2 == 0 else "2026-12-21"
        ref = "https://chatgpt.com/" if i % 10 == 0 else ""
        http_json(
            args.backend_url,
            "POST",
            f"/api/public/analytics/visit?host={urllib.parse.quote(site_a1['testDomain'])}",
            body={
                "path": "/" if i % 3 == 0 else "/products",
                "visitorId": vid,
                "sessionId": f"perf-sess-{i:04d}",
                "countryRegion": "US" if i % 2 == 0 else "DE",
                "deviceType": "MOBILE" if i % 3 == 0 else "DESKTOP",
                "referrerUrl": ref,
                "userAgent": "GPTBot/1.0" if i % 20 == 0 else "Mozilla/5.0",
                "occurredAtUtc": f"{day}T12:{i % 60:02d}:00Z",
            },
        )
    for i in range(20):
        http_json(
            args.backend_url,
            "POST",
            f"/api/public/analytics/visit?host={urllib.parse.quote(site_a2['testDomain'])}",
            body={
                "path": "/",
                "visitorId": f"perf-vis-{i:03d}",
                "sessionId": f"perf-sess-a2-{i:04d}",
                "countryRegion": "US",
                "deviceType": "DESKTOP",
                "referrerUrl": "",
                "userAgent": "Mozilla/5.0",
                "occurredAtUtc": f"2026-12-20T14:{i % 60:02d}:00Z",
            },
        )

    fixture = {
        "seededAt": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "backendUrl": args.backend_url,
        "workspaceA": {
            "workspaceId": ent_a["workspaceId"],
            "username": "perf-alpha@test.local",
            "password": "Perf@123456",
            "siteA1": {"id": site_a1["id"], "host": site_a1["testDomain"], "publishedProducts": len(published_slugs), "sampleSlugs": published_slugs[:5]},
            "siteA2": {"id": site_a2["id"], "host": site_a2["testDomain"]},
            "publicAssetIds": public_asset_ids,
            "privateAssetId": private_asset_id,
        },
        "workspaceB": {
            "workspaceId": ent_b["workspaceId"],
            "username": "perf-beta@test.local",
            "password": "Perf@123456",
            "siteB1": {"id": site_b1["id"], "host": site_b1["testDomain"], "assetId": beta_asset["id"]},
        },
    }
    os.makedirs(os.path.dirname(args.output), exist_ok=True)
    with open(args.output, "w", encoding="utf-8") as f:
        json.dump(fixture, f, ensure_ascii=False, indent=2)

    print(f"[seed] Done in {time.time() - t0:.1f}s -> {args.output}")


if __name__ == "__main__":
    main()
