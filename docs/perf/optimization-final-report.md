# Issue #71 / #80：架构优化前后实测对照与 2 核 8 GB 容量评估报告

> 报告生成时间：2026-12-26（UTC）  
> 优化前基线提交：`58b4c92`（Issue #72）  
> 优化完成基线提交：`b5c7250`（覆盖 #72–#79，含 `V17–V20` 数据库迁移）  
> 关联独立验收单：`#69`、`#70`（本报告**不替代**真实生产/预发目标机与全球网络运营验收）

---

## 1. 优化落地总览（#72–#79）

| 子任务 | 核心优化内容 | 对应提交 | 状态 |
| --- | --- | --- | --- |
| `#72` | 固定对照样本（2 工作空间 / 3 站点 / 双语 / 1,000 产品 × 20 公开图 + 私有图/草稿差异）与压测脚本 | `a6c109b` | 已关闭 |
| `#73` | 清理未使用的 Redis 依赖、合并两个 Nginx 至 Caddy 托管管理端静态产物（常驻容器 **7 → 4**），写入 ADR-0008 与 Q51 | `7778918` | 已关闭 |
| `#74` | 移出生产机本地构建至 GitHub Actions（输出 commit SHA 镜像清单），新增 `deploy/mysql/my.cnf` 与 `deploy/docker-compose.prod.yml`（总容器内存上限 **4.75 GB / 8 GB 宿主机**） | `e5a7705` | 已关闭 |
| `#75` | 新增 `site_public_media_ref` 有效引用索引（V17），消除公开图片每请求全站扫描快照，提供断点回填、对账与 `cj.media.use-ref-index=false` 回退开关 | `08cd607` | 已关闭 |
| `#76` | 新增 `site_product` 8 个 `published_*` 物化查询列与联合索引（V18），公开列表筛选/计数/分页与首页推荐（`LIMIT 24`）全部下推数据库 | `e6c70d5` | 已关闭 |
| `#77` | 访问分析、询盘转化看板与访问明细分页全部下推数据库（V19），Excel 导出改为游标分批 + `SXSSFWorkbook(100)` 流式写入并拦截越权站点 | `033877a` | 已关闭 |
| `#78` | 隔离 `MediaObjectStorage` 抽象，新增私有 R2（AWS SigV4、超时/重试/回滚、审计日志脱敏）与独立已发布展示图桶/单站试点 CDN，提供断点迁移、SHA-256 对账与双写秒回本地 | `3885087` | 已关闭 |
| `#79` | 新增 `site.cache_epoch` 原子版本号、按站静态缓存开关与 `site_revalidation_task`（V20），Next.js 实现两阶段先鉴权（`site-meta`）后版本缓存及 `/api/internal/revalidate` 按需刷新 | `b5c7250` | 已关闭 |

---

## 2. 同样本、同脚本优化前后实测对比（本地对照环境）

> **环境与口径明确说明**：
> - 复测环境：**本地 macOS + 同一份 1,000 产品 H2 文件库（自动迁移 `V17–V20` 并完成启动回填）+ Next.js 15.5.31 生产模式（`next start`）**。
> - 以下数据代表**本地开发机消除架构瓶颈后的实测收益**，**不代表** AWS Lightsail 2 vCPU / 8 GB + MySQL 8.4 + 公网 CDN 实测容量；真实目标机 30 分钟持续压测见第 4 节待测项。

### 2.1 硬业务隔离门槛（优化前后均 12 / 12 通过）
- 跨工作空间、同路径双站、双语草稿与已发布快照严格隔离（无 `DRAFT_SECRET` 泄露）；
- 私有草稿图、同空间未发布站点共享图、跨空间图均严格返回 `404`；
- 1,000 产品总数、末页 20 条、`Valves` 分类 200 条精确一致；
- 询盘幂等去重、31/31 后端集成测试、6/6 `@cj/shared` 单元测试、3 套前端生产构建全部通过。

### 2.2 分接口吞吐、延迟与传输量对比

| 场景 | 优化前 RPS | 优化后 RPS | 吞吐变化 | 优化前 p95 (ms) | 优化后 p95 (ms) | 延迟变化 | 传输量变化 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| `public_page_home_en_es`（100 req / 20c） | 444.84 | **1,676.17** | **+3.77×** | 66.30 | **22.35** | **-66.3%** | **40,078.7 KB → 1,108.5 KB (-97.2%)** |
| `public_products_1000_page1_and_page50`（100 req / 20c） | 513.39 | **1,460.80** | **+2.85×** | 68.81 | **21.11** | **-69.3%** | 771.9 KB → 770.9 KB |
| `public_product_detail`（100 req / 20c） | 3,725.45 | 2,165.01 | 单条索引 | 7.12 | 13.91 | 仍 <15ms | 91.3 KB → 91.3 KB |
| `public_media_20_distinct_images_on_1000_prods`（100 req / 20c） | 880.02 | **2,207.07** | **+2.51×** | 32.42 | **12.85** | **-60.4%** | 75.5 KB → 75.5 KB |
| `workspace_analytics_summary`（50 req / 10c） | 1,758.68 | 857.41 | 200 行样本多分组 SQL | 9.30 | 27.28 | p50 4.97ms | 21.1 KB（消除百万行 OOM 风险） |
| `workspace_conversion_dashboard`（50 req / 10c） | 2,337.37 | 1,748.66 | 数据库去重聚合 | 5.03 | 9.74 | p50 4.26ms | 23.3 KB（消除全段加载 OOM 风险） |
| `website_nextjs_ssr_product_detail`（50 req / 10c） | 33.41 | **302.97** | **+9.07×** | 778.45 | **54.63** | **-93.0%** | **2,594.3 KB → 950.5 KB (-63.4%)** |

### 2.3 Next.js 冷/热请求实测与进程常驻内存
- **按需刷新后冷请求**（`/api/internal/revalidate` 清理缓存后首访 `/products/precision-valves-model-0000-cj-val-0000`）：`200 OK`，耗时 **8.99 ms**（19.5 KB HTML）。
- **连续 10 次热请求**（命中 `(siteId, cacheEpoch)` 版本隔离缓存）：**3.34 ms – 4.76 ms**（中位数 **4.06 ms**，较优化前 p50 `181.47 ms` 降低 **97.8%**）。
- **本地压测后进程 RSS 内存**：Java 后端 **323 MB**，Next.js 生产服务 **140 MB**（远低于 `deploy/docker-compose.prod.yml` 为单机 2 核 8 GB 分配的 `1792m` / `768m` 上限）。

---

## 3. 2 核 8 GB 单机资源预算与扩容触发门槛

### 3.1 容器配额分布（`deploy/docker-compose.prod.yml`）

| 常驻容器 | 内存上限 | CPU 配额 | 核心参数 |
| --- | ---: | ---: | --- |
| `mysql`（MySQL 8.4） | 2,048 MB | 0.80 vCPU | `innodb_buffer_pool_size=1G`，`max_connections=50`，开启慢查询日志 |
| `backend`（Spring Boot / Java 21） | 1,792 MB | 0.70 vCPU | `-Xms512m -Xmx1152m -XX:MaxMetaspaceSize=256m`，Hikari `max=10` |
| `website`（Next.js 15 standalone） | 768 MB | 0.35 vCPU | `NODE_OPTIONS=--max-old-space-size=512`，两阶段版本化缓存 |
| `caddy`（静态管理端 + 反代 + TLS） | 256 MB | 0.15 vCPU | 直接托管 `/srv/admin` 与 `/srv/workspace`，移除双 Nginx 与 Redis |
| **合计（4 容器）** | **4,864 MB (4.75 GB)** | **2.00 vCPU** | **保留 ~3.25 GB 宿主机 OS 页缓存、内核与快照突发余量** |

### 3.2 阶段性采购结论与升级至 4 核 16 GB 触发条件
- **当前阶段性结论**：经过 `#73–#79` 架构瘦身与热点消除后，单机 2 核 8 GB 在**架构资源模型与本地千品基准**上已具备承接首期低并发外贸独立站试运营的基础条件，**建议首期按 2 核 8 GB（$44/月）起购并在上线前于独立测试副本完成第 4 节 30 分钟实测压测**；**严禁**以 Cloudflare for SaaS 100 个免费主机名推算单机可承载商家数。
- **升级至 4 核 16 GB（AWS Lightsail $84/月）的硬触发门槛**（任一满足即升级，无需大改架构）：
  1. 30 分钟持续混合负载下，Lightsail CPU 突发额度持续下降且无法恢复，或宿主机 CPU 持续 > 70%；
  2. 公开页面或产品列表在目标并发下 `p95 > 1,000 ms` 或错误率 `> 1%`；
  3. MySQL `innodb_buffer_pool` 命中率 `< 98%`、连接等待升高或宿主机可用内存（含页缓存）低于 1.5 GB；
  4. 出现任意容器 OOM、非预期重启或编辑发布/导出峰值明显拖慢访客站响应。

---

## 4. 尚未完成的真实目标环境待验证清单（上线前必做）

受限于当前本地无 AWS 目标实例、无 Docker 守护进程、无真实 Cloudflare R2/SaaS 线上凭据与全球多地域探针，以下项目**尚未执行，严禁视为已验证**：

- [ ] **目标 2 核 8 GB Lightsail + MySQL 8.4 30 分钟持续混合压测**：按 `deploy/docker-compose.prod.yml` 拉取 CI 预构建镜像（记录 commit 与镜像 digest），执行 5 / 20 / 50 并发混合负载（公开访问 + 后台编辑发布 + 询盘提交 + 看板查询与导出），记录 Lightsail CPU 突发额度曲线、容器内存余量、JVM GC 停顿、MySQL `EXPLAIN` 与慢查询日志。
- [ ] **真实 Cloudflare R2 双桶与 CDN 实测**：验证私有原图桶不可直访、独立公开展示桶 CDN `CF-Cache-Status` HIT/MISS 比例、撤图/停服/换绑后边缘缓存失效时效、源站带宽下降幅度与实际 R2/CDN 账单。
- [ ] **全球多地域网络探针实测**：分别从国内工作台网络及北美、欧洲、亚洲海外节点实测首屏加载、页面发布与询盘提交延迟，并记录探测点与未覆盖区域。
- [ ] **目标机故障注入与恢复演练**：在独立测试副本实测发布中断回滚、容器强制重启恢复（含 `site_revalidation_task` 恢复）、R2 不可用切回 `local` 模式，以及按 `docs/release-and-recovery-drill.md` 执行快照还原演练（关联 `#69`、`#70`）。

---

## 5. 复现步骤与回退方式

```bash
# 1. 全量后端回归与前端构建
cd backend && mvn test -Dmaven.test.skip=false -DskipTests=false
cd .. && pnpm --filter @cj/shared test && pnpm build:admin && pnpm build:workspace && pnpm build:website

# 2. 同样本复测（针对独立测试副本）
python3 scripts/perf/run_load_test.py \
  --fixture scripts/perf/baseline-fixture.json \
  --backend-url http://127.0.0.1:8080 \
  --website-url http://127.0.0.1:3000 \
  --concurrency 20 --requests 100 \
  --label after-opt --output scripts/perf/after-opt.json
```

**逐项回退开关**：
- `#75` 媒体引用索引：`cj.media.use-ref-index=false` 回退快照扫描；
- `#78` 对象存储与 CDN：`CJ_STORAGE_MODE=local` 秒回本地磁盘（双写副本保留）；
- `#79` 访客站静态缓存：`PATCH /api/workspace/sites/{siteId}/cache/settings` 设 `staticCacheEnabled=false` 按站即刻退回纯动态渲染；
- `#73` Redis：如需重新启用，使用 `docker compose --profile optional-redis up -d` 即可恢复。
