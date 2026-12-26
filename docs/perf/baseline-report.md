# Issue #72：可重复负载基线与业务对照样本报告

> 基线提交：`58b4c92`（架构优化前，2026-12-26）  
> 目标：建立可重复执行的测试样本与基准压测脚本，记录优化前实测数据，作为 `#73–#80` 的前后对照依据。压测档位仅用于探索瓶颈，**不等于容量承诺**。

## 1. 复现步骤（仅针对本地或独立测试副本，绝不打生产）

```bash
# 1. 生成 2 工作空间 / 3 站点 / 双语 / 1,000 产品 × 20 张不同图片 / 私有图与草稿差异样本
python3 scripts/perf/seed_baseline.py \
  --backend-url http://127.0.0.1:8080 \
  --product-count 1000 \
  --image-count 20 \
  --output scripts/perf/baseline-fixture.json

# 2. 执行并发基准采样与 12 项硬业务隔离校验
python3 scripts/perf/run_load_test.py \
  --fixture scripts/perf/baseline-fixture.json \
  --backend-url http://127.0.0.1:8080 \
  --website-url http://127.0.0.1:3000 \
  --concurrency 20 \
  --requests 100 \
  --label before-opt \
  --output scripts/perf/before-opt.json
```

脚本入口：[seed_baseline.py](file:///Users/jiangruliang/IdeaProjects/cj/scripts/perf/seed_baseline.py)、[run_load_test.py](file:///Users/jiangruliang/IdeaProjects/cj/scripts/perf/run_load_test.py)。

## 2. 固定对照样本规模

| 维度 | 固定配置 |
| --- | --- |
| 工作空间 / 站点 | 2 工作空间（`perf-alpha@test.local`、`perf-beta@test.local`）、3 站点（`site-a1`、`site-a2`、`site-b1`） |
| 路径与语言 | 三站均含同路径 `/`、`/products`；启用 `en` + `es` 双语（含草稿与已发布内容差异） |
| 产品与图片 | `site-a1` 含 **1,000 个已发布产品**（5 分类，每类 200 个）+ 1 个未发布草稿产品；**20 张不同公开图片** + 1 张仅草稿私有图；`site-a2` 共享图 0、未发布图 1；`site-b1` 跨空间独立图 |
| 访问事件样本 | 200 条访问事件（180 条在 `site-a1` 跨两天、含 `GPTBot` 爬虫与 `chatgpt.com` AI 引荐；20 条在 `site-a2` 与 `site-a1` 重叠访客） |
| 外部依赖控制 | `CJ_MAIL_ENABLED=false`（不发真实邮件），不调用外部付费模型 |

## 3. 优化前本地基线实测结果（`before-opt`）

> 环境说明：**本地开发机 macOS + H2 文件库（local profile）+ Next.js dev（`http://127.0.0.1:3000`）**；尚未在 AWS Lightsail 2 vCPU / 8 GB + MySQL 8.4 + Cloudflare CDN 目标副本压测（见第 4 节待验证项）。

### 3.1 硬业务门槛核对（12 / 12 通过）
- `site-a1` 公开页展示已发布快照、无草稿 `DRAFT_SECRET` 泄露，西语译文正常；
- `site-b1` 同路径 `/` 与 `site-a1` 完全隔离；
- 私有草稿图返回 `404`；同空间仅在 `site-a1` 发布、未在 `site-a2` 发布的共享图在 `site-a2` 返回 `404`；跨空间图返回 `404`；
- 产品总数严格 `1000`（不含草稿）、第 50 页返回 20 条、`Valves` 分类总数 `200`；
- 询盘同 `submissionKey` 重复提交仅入库 1 条。

### 3.2 分接口性能基线（20 并发 / 每场景 100 请求；看板与 SSR 为 10 并发 / 50 请求）

| 场景 | 并发 | 请求数 | 错误率 | 吞吐 (req/s) | p50 (ms) | p95 (ms) | p99 (ms) | 传输量 (KB) | 观察到的瓶颈 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| `public_page_home_en_es` | 20 | 100 | 0% | 444.84 | 38.60 | 66.30 | 72.89 | **40,078.7** | 单次首页响应 ~400 KB（`featuredProducts` 全量返回 1,000 产品） |
| `public_products_1000_page1_and_page50` | 20 | 100 | 0% | 513.39 | 35.29 | 68.81 | 80.76 | 771.9 | 每次列表请求加载并反序列化全站 1,000 条快照后 Java 内存分页（`#76` 目标） |
| `public_product_detail` | 20 | 100 | 0% | 3725.45 | 4.41 | 7.12 | 7.47 | 91.3 | 单条索引查询已较快 |
| `public_media_20_distinct_images_on_1000_prods` | 20 | 100 | 0% | 880.02 | 19.65 | 32.42 | 38.51 | 75.5 | 每张公开图片全量扫描 1,000 产品快照校验引用（`#75` 目标） |
| `workspace_analytics_summary` | 10 | 50 | 0% | 1758.68 | 4.35 | 9.30 | 9.84 | 21.1 | 内存拉取全段事件明细聚合，随访问量线性恶化（`#77` 目标） |
| `workspace_conversion_dashboard` | 10 | 50 | 0% | 2337.37 | 3.67 | 5.03 | 5.58 | 23.3 | 内存拉取全段访问+询盘明细去重（`#77` 目标） |
| `website_nextjs_ssr_product_detail` | 10 | 50 | 0% | **33.41** | 181.47 | **778.45** | 784.65 | 2,594.3 | `force-dynamic` + `revalidate=0` 无跨请求缓存（`#79` 目标） |

## 4. 目标环境（2 vCPU / 8 GB + MySQL 8.4 + Cloudflare CDN）待测模板

在独立测试副本就绪后，按以下固定条件复跑同一脚本并补录下表（不修改生产）：
- 探索档位：5 / 20 / 50 并发访客，各预热 2 分钟、采样 10 分钟，叠加编辑发布、询盘提交与看板查询；
- 停止条件：错误率 > 1%、p95 > 2,000 ms、出现容器 OOM/重启或 Lightsail CPU 突发额度耗尽；
- 待补录项：源站冷/热访问、CDN HIT/MISS 比例、MySQL 慢查/扫描行数、容器 CPU/峰值内存、JVM GC 停顿、探测地区与带宽。

## 5. 回退方式
本项仅新增压测脚本与报告文档，无线上代码与数据库变更；回退只需移除 `scripts/perf/` 与 `docs/perf/baseline-report.md`。
