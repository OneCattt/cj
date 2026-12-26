# ADR-0008：单机首期将 Redis 调整为可选组件，并由 Caddy 统一托管管理端静态产物

- 状态：已采纳（Issue #73，替代 Q45/Q51 中单机默认必装 Redis 与双 Nginx 容器的部署形态）
- 关联决策：Q45、Q51、ADR-0007

## 背景

全仓代码审计确认：CJ CMS 1.0 后端认证采用无状态 JWT，代运营会话持久化在 MySQL `impersonation_session`，幂等防重依赖 MySQL 唯一索引，异步邮件与 AI 任务状态持久化在 MySQL 表中，Java 业务代码中**不存在任何 Redis 消费者**。同时 `admin` 与 `workspace` 均为纯 Vite 静态 SPA，原部署各自运行一个独立 Nginx 容器，再经 Caddy 二次反代。

## 决策

1. **Redis 改为可选组件**：
   - 从默认运行时移除 `spring-boot-starter-data-redis` 与默认启动的 `redis` 容器，减少单机常驻内存占用、健康检查耦合与故障面；
   - `deploy/docker-compose.yml` 中保留 `redis_data` 卷与 `optional-redis` profile，升级或回退不清除历史数据卷；
   - **重新启用触发条件**：仅当后续进入多实例水平扩容、需要跨节点分布式限流或共享会话/热缓存时再重新引入 Redis。
2. **Caddy 统一托管管理端静态产物**：
   - 通过 `deploy/Dockerfile.caddy` 将 `apps/admin/dist` 与 `apps/workspace/dist` 分别置入 `/srv/admin` 与 `/srv/workspace`，由 Caddy 直接托管；
   - `/api/*` 优先反代至 `backend:8080`；`/assets/*` 启用不可变长缓存；缺失的 `.js/.css/.png` 等资源直接返回 `404`（不回落 `index.html`）；其余路径 `try_files {path} /index.html` 支持 SPA 深链刷新；
   - 保留 `website`（Next.js）容器、真实 `Host` / `X-Forwarded-Host` 透传以及 `on_demand_tls` 的 `/api/public/tls/verify` 域名校验；
   - 默认常驻服务由 **7 个精简为 4 个**（`mysql`、`backend`、`website`、`caddy`）。

## 回退方式

保留原 `apps/admin/Dockerfile`、`apps/workspace/Dockerfile` 与 `redis_data` 卷，如需恢复旧拓扑可直接切回 `58b4c92` 的 Compose 与依赖，无需清理数据卷。
