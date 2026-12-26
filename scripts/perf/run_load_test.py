#!/usr/bin/env python3
from __future__ import annotations
"""
Issue #72 & #80: 可重复的并发负载基准压测与业务正确性核对脚本。
不依赖外部压测工具（纯 Python 3 标准库），支持本地基线与 2 核 8 GB 目标副本同口径复测。

测量与校验内容：
1. 分接口统计吞吐 (req/s)、p50/p95/p99 延迟 (ms)、错误率；
2. 覆盖：公开首页（en/es 双语）、1,000 产品列表（首页/第 50 页/分类筛选）、产品详情、20 张公开图片回源、
   工作空间访问看板、跨站询盘转化看板、买家询盘幂等提交；
3. 硬业务校验：绝不只看 HTTP 200，强制核对真实页面内容、无草稿泄露、跨站/跨空间隔离、私有图 404、
   同空间未发布给 B 站的共享图 404、询盘幂等防重。
"""

import argparse
import concurrent.futures
import json
import math
import statistics
import time
import urllib.error
import urllib.parse
import urllib.request


def percentile(sorted_vals: list[float], p: float) -> float:
    if not sorted_vals:
        return 0.0
    idx = min(len(sorted_vals) - 1, max(0, math.ceil(len(sorted_vals) * p / 100.0) - 1))
    return round(sorted_vals[idx], 2)


def http_call(url: str, method: str = "GET", headers: dict | None = None, body: bytes | None = None, timeout: int = 15):
    req = urllib.request.Request(url, data=body, headers=headers or {}, method=method)
    t0 = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            payload = resp.read()
            ms = (time.perf_counter() - t0) * 1000.0
            return resp.status, ms, payload, dict(resp.headers)
    except urllib.error.HTTPError as e:
        payload = e.read()
        ms = (time.perf_counter() - t0) * 1000.0
        return e.code, ms, payload, dict(e.headers)
    except Exception as ex:
        ms = (time.perf_counter() - t0) * 1000.0
        return 0, ms, str(ex).encode("utf-8"), {}


def login(backend_url: str, username: str, password: str) -> str:
    st, _, raw, _ = http_call(
        backend_url.rstrip("/") + "/api/workspace/auth/login",
        method="POST",
        headers={"Content-Type": "application/json"},
        body=json.dumps({"username": username, "password": password}).encode("utf-8"),
    )
    if st != 200:
        raise RuntimeError(f"Workspace login failed: {st} {raw}")
    return json.loads(raw.decode("utf-8"))["data"]["accessToken"]


def verify_business_invariants(backend_url: str, website_url: str | None, fixture: dict, token_a: str) -> dict:
    """硬业务门槛校验：跨站隔离、草稿不泄露、私有图与跨站未发布图 404、双语内容正确、询盘幂等。"""
    base = backend_url.rstrip("/")
    a1 = fixture["workspaceA"]["siteA1"]
    a2 = fixture["workspaceA"]["siteA2"]
    b1 = fixture["workspaceB"]["siteB1"]
    assets = fixture["workspaceA"]["publicAssetIds"]
    priv_id = fixture["workspaceA"]["privateAssetId"]
    checks = {}

    # 1. 同路径两站内容隔离 + 草稿不泄露 + 双语正确
    st_a1, _, raw_a1, _ = http_call(f"{base}/api/public/pages?host={urllib.parse.quote(a1['host'])}&path=/&lang=en")
    st_a1_es, _, raw_a1_es, _ = http_call(f"{base}/api/public/pages?host={urllib.parse.quote(a1['host'])}&path=/&lang=es")
    st_b1, _, raw_b1, _ = http_call(f"{base}/api/public/pages?host={urllib.parse.quote(b1['host'])}&path=/&lang=en")
    txt_a1 = raw_a1.decode("utf-8", errors="replace")
    txt_a1_es = raw_a1_es.decode("utf-8", errors="replace")
    txt_b1 = raw_b1.decode("utf-8", errors="replace")

    checks["siteA1_published_content_ok"] = st_a1 == 200 and "ALPHA_MAIN_SITE_V1" in txt_a1 and "DRAFT_SECRET" not in txt_a1
    checks["siteA1_es_translation_ok"] = st_a1_es == 200 and "[ES]" in txt_a1_es
    checks["siteB1_cross_workspace_isolated"] = st_b1 == 200 and "BETA_ISOLATED_SITE_V1" in txt_b1 and "ALPHA_MAIN_SITE_V1" not in txt_b1

    # 2. 图片授权隔离：私有草稿图 404；同空间仅在 A1 发布未在 A2 发布的图，在 A2 返回 404；跨空间 B1 图在 A1 返回 404
    st_ok_img, _, _, _ = http_call(f"{base}/api/public/media/{assets[0]}?host={urllib.parse.quote(a1['host'])}")
    st_priv, _, _, _ = http_call(f"{base}/api/public/media/{priv_id}?host={urllib.parse.quote(a1['host'])}")
    st_a2_unpub, _, _, _ = http_call(f"{base}/api/public/media/{assets[1]}?host={urllib.parse.quote(a2['host'])}")
    st_cross_ws, _, _, _ = http_call(f"{base}/api/public/media/{b1['assetId']}?host={urllib.parse.quote(a1['host'])}")

    checks["public_media_published_200"] = st_ok_img == 200
    checks["private_draft_media_blocked_404"] = st_priv == 404
    checks["same_workspace_unpub_site_media_blocked_404"] = st_a2_unpub == 404
    checks["cross_workspace_media_blocked_404"] = st_cross_ws == 404

    # 3. 1,000 产品列表边界（首页、最后一页、分类组合、草稿产品不可见）
    st_p1, _, raw_p1, _ = http_call(f"{base}/api/public/products?host={urllib.parse.quote(a1['host'])}&page=1&pageSize=20")
    st_last, _, raw_last, _ = http_call(f"{base}/api/public/products?host={urllib.parse.quote(a1['host'])}&page=50&pageSize=20")
    st_cat, _, raw_cat, _ = http_call(f"{base}/api/public/products?host={urllib.parse.quote(a1['host'])}&category=Valves&page=1&pageSize=20")
    p1_data = json.loads(raw_p1.decode())["data"]
    last_data = json.loads(raw_last.decode())["data"]
    cat_data = json.loads(raw_cat.decode())["data"]
    checks["products_total_1000_no_draft_leak"] = (
        st_p1 == 200 and p1_data["total"] == 1000 and "DRAFT_ONLY_SECRET_VALVE" not in raw_p1.decode()
    )
    checks["products_last_page_20_items"] = st_last == 200 and len(last_data["products"]) == 20
    checks["products_category_valves_200_total"] = st_cat == 200 and cat_data["total"] == 200

    # 4. 询盘幂等提交防重
    sub_key = f"perf-idem-{int(time.time())}"
    inq_body = json.dumps({
        "submissionKey": sub_key,
        "visitorKey": "perf-buyer-001",
        "buyerName": "Perf Buyer",
        "buyerEmail": "perf-buyer@example.test",
        "message": "Baseline idempotency check",
    }).encode("utf-8")
    s1, _, r1, _ = http_call(f"{base}/api/public/inquiries?host={urllib.parse.quote(a1['host'])}", "POST", {"Content-Type": "application/json"}, inq_body)
    s2, _, r2, _ = http_call(f"{base}/api/public/inquiries?host={urllib.parse.quote(a1['host'])}", "POST", {"Content-Type": "application/json"}, inq_body)
    d1 = json.loads(r1.decode())["data"]
    d2 = json.loads(r2.decode())["data"]
    checks["inquiry_idempotent_single_record"] = s1 == 200 and s2 == 200 and d1["inquiryId"] == d2["inquiryId"] and d1["newlyCreated"] is True and d2["newlyCreated"] is False

    # 5. 可选：Next.js 公开展示站 SSR 页面核对
    if website_url:
        st_ssr, _, raw_ssr, _ = http_call(website_url.rstrip("/") + "/", headers={"Host": a1["host"]})
        checks["website_ssr_200_and_content_ok"] = st_ssr == 200 and "ALPHA_MAIN_SITE_V1" in raw_ssr.decode("utf-8", errors="replace")

    return checks


def bench_scenario(name: str, concurrency: int, requests_count: int, fn):
    latencies = []
    errors = 0
    bytes_total = 0
    t_start = time.perf_counter()

    def worker(i: int):
        return fn(i)

    with concurrent.futures.ThreadPoolExecutor(max_workers=concurrency) as pool:
        for status, ms, payload, _ in pool.map(worker, range(requests_count)):
            latencies.append(ms)
            bytes_total += len(payload)
            if status != 200:
                errors += 1

    elapsed = max(0.001, time.perf_counter() - t_start)
    latencies.sort()
    return {
        "scenario": name,
        "concurrency": concurrency,
        "requests": requests_count,
        "errors": errors,
        "errorRatePct": round(errors * 100.0 / max(1, requests_count), 2),
        "rps": round(requests_count / elapsed, 2),
        "p50Ms": percentile(latencies, 50),
        "p95Ms": percentile(latencies, 95),
        "p99Ms": percentile(latencies, 99),
        "avgMs": round(statistics.mean(latencies), 2) if latencies else 0.0,
        "totalKB": round(bytes_total / 1024.0, 1),
    }


def main():
    parser = argparse.ArgumentParser(description="Run Issue #72/#80 load benchmark")
    parser.add_argument("--fixture", default="scripts/perf/baseline-fixture.json")
    parser.add_argument("--backend-url", default=None)
    parser.add_argument("--website-url", default="http://127.0.0.1:3000")
    parser.add_argument("--concurrency", type=int, default=20)
    parser.add_argument("--requests", type=int, default=120)
    parser.add_argument("--label", default="baseline")
    parser.add_argument("--output", default=None)
    args = parser.parse_args()

    with open(args.fixture, "r", encoding="utf-8") as f:
        fixture = json.load(f)

    backend = (args.backend_url or fixture["backendUrl"]).rstrip("/")
    website = args.website_url.rstrip("/") if args.website_url else None
    ws_a = fixture["workspaceA"]
    a1 = ws_a["siteA1"]
    assets = ws_a["publicAssetIds"]
    sample_slug = a1["sampleSlugs"][0]

    token_a = login(backend, ws_a["username"], ws_a["password"])
    auth_headers = {"Authorization": f"Bearer {token_a}"}

    print(f"[bench:{args.label}] Verifying business invariants ...")
    checks = verify_business_invariants(backend, website, fixture, token_a)
    failed_checks = [k for k, v in checks.items() if not v]
    print(f"[bench:{args.label}] Invariant checks: {len(checks) - len(failed_checks)}/{len(checks)} passed")
    if failed_checks:
        print(f"  FAILED: {failed_checks}")

    c = args.concurrency
    n = args.requests
    results = [
        bench_scenario(
            "public_page_home_en_es",
            c,
            n,
            lambda i: http_call(f"{backend}/api/public/pages?host={urllib.parse.quote(a1['host'])}&path=/&lang={'es' if i % 2 else 'en'}"),
        ),
        bench_scenario(
            "public_products_1000_page1_and_page50",
            c,
            n,
            lambda i: http_call(
                f"{backend}/api/public/products?host={urllib.parse.quote(a1['host'])}&page={50 if i % 2 else 1}&pageSize=20"
                + ("&category=Valves" if i % 3 == 0 else "")
            ),
        ),
        bench_scenario(
            "public_product_detail",
            c,
            n,
            lambda i: http_call(f"{backend}/api/public/products/{sample_slug}?host={urllib.parse.quote(a1['host'])}"),
        ),
        bench_scenario(
            "public_media_20_distinct_images_on_1000_prods",
            c,
            n,
            lambda i: http_call(f"{backend}/api/public/media/{assets[i % len(assets)]}?host={urllib.parse.quote(a1['host'])}"),
        ),
        bench_scenario(
            "workspace_analytics_summary",
            min(c, 10),
            max(30, n // 2),
            lambda i: http_call(f"{backend}/api/workspace/sites/{a1['id']}/analytics/summary?startDate=2026-12-20&endDate=2026-12-21", headers=auth_headers),
        ),
        bench_scenario(
            "workspace_conversion_dashboard",
            min(c, 10),
            max(30, n // 2),
            lambda i: http_call(f"{backend}/api/workspace/analytics/conversion", headers=auth_headers),
        ),
    ]

    if website:
        results.append(
            bench_scenario(
                "website_nextjs_ssr_product_detail",
                min(c, 10),
                max(40, n // 2),
                lambda i: http_call(f"{website}/products/{sample_slug}", headers={"Host": a1["host"]}),
            )
        )

    report = {
        "label": args.label,
        "timestampUtc": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime()),
        "backendUrl": backend,
        "websiteUrl": website,
        "concurrency": c,
        "requestsPerScenario": n,
        "checks": checks,
        "allChecksPassed": len(failed_checks) == 0,
        "scenarios": results,
    }

    print(json.dumps(report, ensure_ascii=False, indent=2))
    if args.output:
        with open(args.output, "w", encoding="utf-8") as f:
            json.dump(report, f, ensure_ascii=False, indent=2)
        print(f"[bench:{args.label}] Saved report -> {args.output}")

    if failed_checks:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
