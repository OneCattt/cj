# 目标环境发布与备份恢复演练手册（Issue #69 · Q17、Q23、Q28、Q29、Q51）

> 严格约束：所有备份恢复演练必须在**独立测试副本环境**（独立数据库与独立媒体目录）执行，严禁修改真实客户数据。

## 1. 部署产物与版本记录

| 项目 | 记录值 |
| --- | --- |
| Git Commit | `<git rev-parse --short HEAD>` |
| 预构建镜像清单（#74） | 由 `.github/workflows/build-images.yml` 构建并产出 `image-manifest.json`（含 `backend`/`website`/`caddy` 的 `linux/amd64` 架构与 `@sha256` digest）；目标机使用 `deploy/docker-compose.prod.yml` 拉取启动，**不在目标机运行 Maven / pnpm 编译** |
| 数据库迁移版本 | Flyway 增量迁移（`V1–V19`，向后兼容） |
| 2 vCPU / 8 GB 容器资源预算（试验起点） | `mysql`: 2048m / 0.80c (`innodb_buffer_pool_size=1G`, `max_connections=50`)；`backend`: 1792m / 0.70c (`-Xmx1152m`, Hikari=10)；`website`: 768m / 0.35c (`--max-old-space-size=512`)；`caddy`: 256m / 0.15c；合计上限 4.75 GB，预留 >3.2 GB 给 OS 缓存与快照 |
| 反向代理与 TLS | `deploy/Caddyfile.https`（On-Demand TLS `ask` -> `/api/public/tls/verify`，统一托管 `admin`/`workspace` 静态产物） |

### 目标机安装、升级与启动失败回退（保留全部数据卷）

```bash
# 首次安装或升级至指定预构建标签（严禁 --build）
IMAGE_TAG=sha-<new_commit> docker compose -f deploy/docker-compose.prod.yml --env-file deploy/.env pull
IMAGE_TAG=sha-<new_commit> docker compose -f deploy/docker-compose.prod.yml --env-file deploy/.env up -d

# 启动失败立即回退至上一已验证标签或 digest（绝不加 -v，保留 mysql_data / media_data / caddy_data）
IMAGE_TAG=sha-<prev_commit> docker compose -f deploy/docker-compose.prod.yml --env-file deploy/.env up -d
```

## 2. 数据库与媒体目录备份（发布前必做）

```bash
# 1. MySQL 逻辑全量备份（保持一致性快照）
mysqldump --single-transaction --routines --triggers -u "$DB_USER" -p"$DB_PASS" cj_cms > "backup/cj_cms_$(date +%Y%m%d_%H%M%S).sql"

# 2. 媒体原图目录归档
tar -czf "backup/media_$(date +%Y%m%d_%H%M%S).tar.gz" /data/cj-cms/media
```

## 3. 测试副本恢复与核对步骤

1. **还原测试副本**：将备份导入独立测试库 `cj_cms_drill` 与独立媒体目录 `/data/cj-cms-drill/media`，启动应用并验证 Flyway 无报错。
2. **自定义域名与证书校验（#63）**：
   - 验证 `/api/public/tls/verify?domain=<主域>` 返回 `200`，未绑定/停服域名返回 `404`。
   - 访问非主域验证 301 跳转主域且无跨站串缓存。
3. **版本回退与缓存失效（#29）**：
   - 在测试副本执行整站回退或单页回退，确认公开页版本号回退并立即反映最新线上版本，且已有询盘/积分流水不受影响。
4. **停服与续期隔离（#12、#63）**：
   - 执行手工停服 -> 确认测试域与自定义主域均返回 `404`；
   - 执行续期 -> 确认有效期顺延但**不会**解除手工停服；解除手工停服后双域恢复访问。

## 4. 应用回退与数据恢复条件

- **仅应用代码回退**（无破坏性列删除，V14–V16 均为向后兼容增量表/列）：直接回滚 JAR 与前端静态包即可，无需回滚数据库。
- **数据灾难恢复**：停写服务 -> 用最近一次全量备份还原 MySQL + `media` 归档 -> 校验站点页数、询盘条数与积分账本余额一致 -> 恢复流量。

## 5. 待目标环境人工留档项

- [ ] 填写实际部署环境主机、版本号与备份文件路径
- [ ] 附测试副本还原后的域名 HTTPS、回退、停服、续期核对截图与时间记录
